/*
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
 * details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 */
package net.sf.l2j.mmocore;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.java_websocket.WebSocket;
import org.java_websocket.WebSocketImpl;
import org.java_websocket.drafts.Draft;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.exceptions.InvalidDataException;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.handshake.ServerHandshakeBuilder;
import org.java_websocket.protocols.Protocol;
import org.java_websocket.server.WebSocketServer;

/**
 * Native WebSocket entry point for browser clients.<br>
 * Each browser connection is handed to the selector through a loopback socket. The selector is told the browser address beforehand, so the resulting {@link MMOConnection} reports the real peer and every existing protection (accept filter, bans, flood protectors) applies unchanged.<br>
 * Binary messages carry the regular length-prefixed legacy packets. Outgoing packets are sent one per message.<br>
 * Connections from trusted proxies (e.g. Cloudflare) are attributed to the address in the configured real IP header instead of the proxy address.
 */
public final class WebSocketListener extends WebSocketServer
{
	private static final Logger _log = Logger.getLogger(WebSocketListener.class.getName());

	private static final int HEADER_SIZE = 2;
	private static final int MAX_FRAME_SIZE = 0xFFFF;
	// Close a browser that stops reading instead of queueing without bound
	private static final int MAX_QUEUED_FRAMES = 4096;
	// Close a browser that sends faster than the hand-off socket drains
	private static final int MAX_QUEUED_BYTES = 256 * 1024;
	private static final String CF_RETRY_PROTOCOL = "cf-retry-v1";
	private static final int CF_RETRY_SECONDS = 15;
	private static final int TOKEN_BYTES = 32;
	private static final int DATA = 0, ACK = 1, TOKEN = 2, RESUME = 3, RESUMED = 4, START = 5;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final SelectorThread<?> _selectorThread;
	private final InetSocketAddress _handOffTarget;
	private final boolean _allowAnyOrigin;
	private final Set<String> _allowedOrigins = new HashSet<>();
	private final List<Subnet> _trustedProxies = new ArrayList<>();
	private final String _realIpHeader;
	private final ConcurrentHashMap<String, HandOff> _cfSessions = new ConcurrentHashMap<>();
	private final Semaphore _cfDetached = new Semaphore(128);
	private volatile boolean _stopping;

	/**
	 * @param selectorThread the selector that serves the regular TCP listener
	 * @param bindAddress WebSocket bind address, null for all available addresses
	 * @param port WebSocket port
	 * @param tcpBindAddress bind address of the regular TCP listener, null for all available addresses
	 * @param tcpPort port of the regular TCP listener
	 * @param allowedOrigins comma separated Origin allowlist, * allows any, empty rejects every browser
	 * @param trustedProxies comma separated proxy addresses or CIDR ranges allowed to set the real IP header, empty trusts none
	 * @param realIpHeader header holding the browser address on connections from a trusted proxy, the last entry is used when it is a list
	 */
	public WebSocketListener(SelectorThread<?> selectorThread, InetAddress bindAddress, int port, InetAddress tcpBindAddress, int tcpPort, String allowedOrigins, String trustedProxies, String realIpHeader)
	{
		this(selectorThread, bindAddress, port, tcpBindAddress, tcpPort, allowedOrigins, trustedProxies, realIpHeader, false);
	}

	public WebSocketListener(SelectorThread<?> selectorThread, InetAddress bindAddress, int port, InetAddress tcpBindAddress, int tcpPort, String allowedOrigins, String trustedProxies, String realIpHeader, boolean cfRetry)
	{
		super(bindAddress == null ? new InetSocketAddress(port) : new InetSocketAddress(bindAddress, port), drafts(cfRetry));

		_selectorThread = selectorThread;
		_handOffTarget = new InetSocketAddress(tcpBindAddress == null ? InetAddress.getLoopbackAddress() : tcpBindAddress, tcpPort);

		final List<String> origins = Arrays.asList(allowedOrigins.trim().toLowerCase(Locale.ROOT).split("\\s*,\\s*"));
		_allowAnyOrigin = origins.contains("*");
		for (String origin : origins)
		{
			if (!origin.isEmpty() && !origin.equals("*"))
			{
				_allowedOrigins.add(origin);
			}
		}
		if (!_allowAnyOrigin && _allowedOrigins.isEmpty())
		{
			_log.warning("WebSocketAllowedOrigins is empty, every browser connection on port " + port + " will be refused.");
		}

		for (String proxy : trustedProxies.trim().split("\\s*,\\s*"))
		{
			if (proxy.isEmpty())
			{
				continue;
			}
			try
			{
				_trustedProxies.add(Subnet.parse(proxy));
			}
			catch (IllegalArgumentException e)
			{
				_log.warning("WebSocketTrustedProxies: ignoring invalid entry " + proxy + ".");
			}
		}
		_realIpHeader = realIpHeader.trim();
		if (!_trustedProxies.isEmpty() && _realIpHeader.isEmpty())
		{
			_log.warning("WebSocketRealIpHeader is empty, every browser connection through a trusted proxy on port " + port + " will be refused.");
		}

		setReuseAddr(true);
		setTcpNoDelay(true);
		setDaemon(true);
	}

	private static List<Draft> drafts(boolean cfRetry)
	{
		final Draft legacy = new Draft_6455(Collections.emptyList(), MAX_FRAME_SIZE);
		return cfRetry ? List.of(new Draft_6455(Collections.emptyList(), List.of(new Protocol(CF_RETRY_PROTOCOL)), MAX_FRAME_SIZE + 1), legacy) : List.of(legacy);
	}

	@Override
	public ServerHandshakeBuilder onWebsocketHandshakeReceivedAsServer(WebSocket ws, Draft draft, ClientHandshake request) throws InvalidDataException
	{
		if (!_allowAnyOrigin)
		{
			// A missing Origin header is refused as well
			final String origin = request.getFieldValue("Origin");
			if ((origin == null) || !_allowedOrigins.contains(origin.trim().toLowerCase(Locale.ROOT)))
			{
				throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "Origin not allowed");
			}
		}

		final InetSocketAddress peer = resolvePeer(ws.getRemoteSocketAddress(), request);
		if (peer == null)
		{
			throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "Connection refused");
		}

		final IAcceptFilter filter = _selectorThread.getAcceptFilter();
		if ((filter != null) && !filter.accept(peer.getAddress()))
		{
			throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "Connection refused");
		}

		final ServerHandshakeBuilder response = super.onWebsocketHandshakeReceivedAsServer(ws, draft, request);
		// Picked up by onOpen
		ws.setAttachment(peer);
		return response;
	}

	/**
	 * @param remote the TCP peer of the WebSocket
	 * @param request
	 * @return the browser address, the real IP header value when the TCP peer is a trusted proxy, or null when a trusted proxy did not send a valid one
	 */
	private InetSocketAddress resolvePeer(InetSocketAddress remote, ClientHandshake request)
	{
		if (!isTrustedProxy(remote.getAddress()))
		{
			return remote;
		}

		final String header = _realIpHeader.isEmpty() ? null : request.getFieldValue(_realIpHeader);
		if ((header != null) && !header.isBlank())
		{
			// Proxies append to forwarding lists, so the last entry is the one the trusted proxy saw
			final String value = header.substring(header.lastIndexOf(',') + 1).trim();
			try
			{
				return new InetSocketAddress(InetAddress.ofLiteral(value), remote.getPort());
			}
			catch (IllegalArgumentException e)
			{
			}
		}

		_log.warning("WebSocket connection from trusted proxy " + remote.getAddress().getHostAddress() + " has no valid " + _realIpHeader + " header, refusing.");
		return null;
	}

	private boolean isTrustedProxy(InetAddress address)
	{
		for (Subnet subnet : _trustedProxies)
		{
			if (subnet.contains(address))
			{
				return true;
			}
		}
		return false;
	}

	@Override
	public void onOpen(WebSocket ws, ClientHandshake handshake)
	{
		final InetSocketAddress peer = ws.getAttachment();
		if ((ws.getDraft() instanceof Draft_6455 draft) && (draft.getProtocol() != null) && CF_RETRY_PROTOCOL.equals(draft.getProtocol().getProvidedProtocol()))
		{
			final PendingRetry pending = new PendingRetry(peer, handshake.getFieldValue("Origin"));
			ws.setAttachment(pending);
			CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(() ->
			{
				if (ws.<Object> getAttachment() == pending)
				{
					ws.close(CloseFrame.POLICY_VALIDATION, "CF retry handshake timed out");
				}
			});
			return;
		}
		openHandOff(ws, peer, null);
	}

	private void openHandOff(WebSocket ws, InetSocketAddress peer, String origin)
	{
		SocketChannel handOff = null;
		SocketAddress handOffAddress = null;
		try
		{
			handOff = SocketChannel.open();
			handOff.bind(new InetSocketAddress(_handOffTarget.getAddress(), 0));
			handOffAddress = handOff.getLocalAddress();

			// Register before connecting, the selector may accept as soon as the connection is established
			_selectorThread.registerWebSocketPeer(handOffAddress, peer);
			handOff.connect(_handOffTarget);
			handOff.socket().setTcpNoDelay(true);
		}
		catch (IOException e)
		{
			_log.log(Level.WARNING, "WebSocket hand-off to " + _handOffTarget + " failed: " + e.getMessage());
			if (handOffAddress != null)
			{
				_selectorThread.unregisterWebSocketPeer(handOffAddress);
			}
			closeQuietly(handOff);
			ws.close(CloseFrame.TRY_AGAIN_LATER);
			return;
		}

		final HandOff connection = new HandOff(handOff, peer, ws, origin);
		synchronized (ws)
		{
			if (_stopping || !ws.isOpen())
			{
				closeQuietly(handOff);
				return;
			}
			ws.setAttachment(connection);
			if (origin != null)
			{
				final byte[] welcome = new byte[1 + TOKEN_BYTES];
				welcome[0] = TOKEN;
				final byte[] token = new byte[TOKEN_BYTES];
				RANDOM.nextBytes(token);
				connection._token = HexFormat.of().formatHex(token);
				_cfSessions.put(connection._token, connection);
				System.arraycopy(token, 0, welcome, 1, token.length);
				connection.sendControl(ws, welcome);
			}
		}

		Thread.ofVirtual().name("WebSocketHandOff-" + peer).start(() -> pump(connection));
		Thread.ofVirtual().name("WebSocketWriter-" + peer).start(() -> write(connection));
	}

	/**
	 * Forwards server packets from the hand-off socket to the browser, one legacy packet per message.
	 * @param connection
	 */
	private static void pump(HandOff connection)
	{
		final SocketChannel handOff = connection._channel;
		final ByteBuffer buf = ByteBuffer.allocate(MAX_FRAME_SIZE * 2).order(ByteOrder.LITTLE_ENDIAN);
		try
		{
			while (handOff.read(buf) >= 0)
			{
				buf.flip();
				while (buf.remaining() >= HEADER_SIZE)
				{
					final int size = buf.getShort(buf.position()) & 0xFFFF;
					if (size < HEADER_SIZE)
					{
						throw new IOException("Invalid packet length " + size);
					}
					if (buf.remaining() < size)
					{
						break;
					}

					final byte[] packet = new byte[size];
					buf.get(packet);
					if (!connection.sendPacket(packet))
					{
						_log.warning("WebSocket client " + connection._peer + " is not reading, closing.");
						connection.close(CloseFrame.POLICY_VALIDATION, "Too slow");
						return;
					}
				}
				buf.compact();
			}
		}
		catch (Exception e)
		{
			if (handOff.isOpen())
			{
				_log.log(Level.FINE, "WebSocket hand-off for " + connection._peer + " failed: " + e.getMessage());
			}
		}
		finally
		{
			connection.close(CloseFrame.NORMAL, "");
		}
	}

	/**
	 * Forwards browser messages to the hand-off socket in arrival order, off the WebSocket decoder thread.
	 * @param connection
	 */
	private static void write(HandOff connection)
	{
		try
		{
			byte[] data;
			while ((data = connection._queue.take()) != HandOff.CLOSED)
			{
				final ByteBuffer buf = ByteBuffer.wrap(data);
				while (buf.hasRemaining())
				{
					connection._channel.write(buf);
				}
				connection._queuedBytes.addAndGet(-data.length);
			}
		}
		catch (Exception e)
		{
			if (connection._channel.isOpen())
			{
				_log.log(Level.FINE, "WebSocket hand-off write for " + connection._peer + " failed: " + e.getMessage());
			}
		}
		finally
		{
			connection.close(CloseFrame.NORMAL, "");
		}
	}

	@Override
	public void onMessage(WebSocket ws, ByteBuffer message)
	{
		if (ws.<Object> getAttachment() instanceof PendingRetry pending)
		{
			startOrResume(ws, pending, message);
			return;
		}

		if (!(ws.<Object> getAttachment() instanceof HandOff connection) || !connection._channel.isOpen() || !message.hasRemaining())
		{
			return;
		}

		if (connection._origin != null)
		{
			if (!connection.receiveRetryFrame(ws, message))
			{
				connection.close(CloseFrame.POLICY_VALIDATION, "Invalid CF retry frame");
			}
			return;
		}

		if (!connection.enqueue(message))
		{
			_log.warning("WebSocket client " + connection._peer + " is sending too fast, closing.");
			connection.close(CloseFrame.POLICY_VALIDATION, "Too fast");
		}
	}

	private void startOrResume(WebSocket ws, PendingRetry pending, ByteBuffer message)
	{
		if (!_stopping && message.hasRemaining())
		{
			final int type = message.get();
			if ((type == START) && !message.hasRemaining())
			{
				openHandOff(ws, pending.peer(), pending.origin());
				return;
			}
			if ((type == RESUME) && (message.remaining() == TOKEN_BYTES + Integer.BYTES))
			{
				final byte[] token = new byte[TOKEN_BYTES];
				message.get(token);
				final HandOff connection = _cfSessions.get(HexFormat.of().formatHex(token));
				if ((connection != null) && connection.resume(ws, pending, message.order(ByteOrder.BIG_ENDIAN).getInt()))
				{
					_log.info("[CF retry] Resumed WebSocket client " + pending.peer() + ".");
					return;
				}
			}
		}
		ws.close(CloseFrame.POLICY_VALIDATION, "CF retry unavailable");
	}

	private record PendingRetry(InetSocketAddress peer, String origin)
	{
	}

	private static byte[] counterFrame(int type, int counter)
	{
		return ByteBuffer.allocate(1 + Integer.BYTES).put((byte) type).putInt(counter).array();
	}

	@Override
	public void onMessage(WebSocket ws, String message)
	{
		ws.close(CloseFrame.REFUSE, "Binary messages only");
	}

	@Override
	public void onClose(WebSocket ws, int code, String reason, boolean remote)
	{
		if (ws.<Object> getAttachment() instanceof HandOff connection)
		{
			_log.info("WebSocket client " + connection._peer + " closed: " + code + (reason.isEmpty() ? "" : " " + reason) + (remote ? " by client." : " by server."));
			connection.socketClosed(ws, code);
		}
	}

	@Override
	public void onError(WebSocket ws, Exception e)
	{
		if (ws == null)
		{
			_log.log(Level.WARNING, "WebSocket listener error: " + e.getMessage(), e);
			return;
		}
		if ((ws.<Object> getAttachment() instanceof HandOff connection) && (connection._origin == null))
		{
			connection.close(CloseFrame.NORMAL, "");
		}
	}

	@Override
	public void stop(int timeout, String message) throws InterruptedException
	{
		_stopping = true;
		for (HandOff connection : _cfSessions.values())
		{
			connection.close(CloseFrame.GOING_AWAY, message);
		}
		super.stop(timeout, message);
	}

	@Override
	public void onStart()
	{
		setConnectionLostTimeout(30);
	}

	private static void closeQuietly(SocketChannel channel)
	{
		if (channel == null)
		{
			return;
		}

		try
		{
			channel.close();
		}
		catch (IOException e)
		{
		}
	}

	/**
	 * Hand-off socket of one browser with its pending browser to server data.
	 */
	private final class HandOff
	{
		// Wakes up and stops the writer
		static final byte[] CLOSED = new byte[0];

		final SocketChannel _channel;
		final InetSocketAddress _peer;
		final LinkedBlockingQueue<byte[]> _queue = new LinkedBlockingQueue<>();
		final AtomicInteger _queuedBytes = new AtomicInteger();
		final String _origin;
		final ArrayDeque<byte[]> _unacknowledged = new ArrayDeque<>();
		WebSocket _socket;
		String _token;
		int _sent, _acknowledged, _received, _replayBytes;
		long _expires;
		boolean _closed;

		HandOff(SocketChannel channel, InetSocketAddress peer, WebSocket socket, String origin)
		{
			_channel = channel;
			_peer = peer;
			_socket = socket;
			_origin = origin;
		}

		synchronized boolean enqueue(ByteBuffer message)
		{
			if (_closed)
			{
				return false;
			}
			final byte[] data = new byte[message.remaining()];
			message.get(data);
			if (_queuedBytes.addAndGet(data.length) > MAX_QUEUED_BYTES)
			{
				_queuedBytes.addAndGet(-data.length);
				return false;
			}
			_queue.add(data);
			return true;
		}

		synchronized boolean sendPacket(byte[] packet)
		{
			if (_closed)
			{
				return true;
			}
			if ((_socket != null) && (((WebSocketImpl) _socket).outQueue.size() >= MAX_QUEUED_FRAMES))
			{
				return false;
			}
			if (_origin == null)
			{
				_socket.send(packet);
				return true;
			}
			if (((_replayBytes + packet.length + 1) > 1024 * 1024) || (_unacknowledged.size() >= MAX_QUEUED_FRAMES) || (_sent == Integer.MAX_VALUE))
			{
				return false;
			}
			final byte[] frame = new byte[packet.length + 1];
			System.arraycopy(packet, 0, frame, 1, packet.length);
			_unacknowledged.add(frame);
			_replayBytes += frame.length;
			_sent++;
			sendControl(_socket, frame);
			return true;
		}

		void sendControl(WebSocket socket, byte[] frame)
		{
			if (socket != null)
			{
				try
				{
					socket.send(frame);
				}
				catch (WebsocketNotConnectedException e)
				{
					// onClose will detach the transport. Unacknowledged data stays queued.
				}
			}
		}

		synchronized boolean receiveRetryFrame(WebSocket ws, ByteBuffer frame)
		{
			if (_closed || (_socket != ws))
			{
				return true;
			}
			final int type = frame.get();
			if ((type == ACK) && (frame.remaining() == Integer.BYTES))
			{
				return acknowledge(frame.order(ByteOrder.BIG_ENDIAN).getInt());
			}
			if ((type != DATA) || (frame.remaining() < HEADER_SIZE) || (_received == Integer.MAX_VALUE) ||
				((frame.order(ByteOrder.LITTLE_ENDIAN).getShort(frame.position()) & 0xFFFF) != frame.remaining()))
			{
				return false;
			}
			if (!enqueue(frame))
			{
				return false;
			}
			sendControl(ws, counterFrame(ACK, ++_received));
			return true;
		}

		private boolean acknowledge(int received)
		{
			// A replacement transport acknowledges the receiver's queue before replay starts.
			if ((received < _acknowledged) || (received > _sent))
			{
				return false;
			}
			while (_acknowledged < received)
			{
				_replayBytes -= _unacknowledged.removeFirst().length;
				_acknowledged++;
			}
			return true;
		}

		boolean resume(WebSocket ws, PendingRetry pending, int received)
		{
			final WebSocket previous;
			synchronized (ws)
			{
				synchronized (this)
				{
					if (_closed || _stopping || !_channel.isOpen() || !ws.isOpen() || !_peer.getAddress().equals(pending.peer().getAddress()) || !_origin.equals(pending.origin()) || ((_expires != 0) && (System.nanoTime() - _expires >= 0)) || !acknowledge(received))
					{
						return false;
					}
					previous = _socket;
					releaseLease();
					ws.setAttachment(this);
					_socket = ws;
					sendControl(ws, counterFrame(RESUMED, _received));
					for (byte[] frame : _unacknowledged)
					{
						sendControl(ws, frame);
					}
				}
			}
			if (previous != null)
			{
				previous.close(CloseFrame.NORMAL, "CF retry replaced transport");
			}
			return true;
		}

		void socketClosed(WebSocket ws, int code)
		{
			synchronized (this)
			{
				if (_closed || (_socket != ws))
				{
					return;
				}
				_socket = null;
				if (!_stopping && (_origin != null) && ((code == CloseFrame.ABNORMAL_CLOSE) || (code == CloseFrame.NOCODE)) && _cfDetached.tryAcquire())
				{
					_expires = System.nanoTime() + TimeUnit.SECONDS.toNanos(CF_RETRY_SECONDS);
					final long lease = _expires;
					CompletableFuture.delayedExecutor(CF_RETRY_SECONDS, TimeUnit.SECONDS).execute(() ->
					{
						synchronized (this)
						{
							if (_expires == lease)
							{
								finish();
							}
						}
					});
					return;
				}
				finish();
			}
		}

		private void releaseLease()
		{
			if (_expires != 0)
			{
				_expires = 0;
				_cfDetached.release();
			}
		}

		private WebSocket finish()
		{
			if (_closed)
			{
				return null;
			}
			_closed = true;
			releaseLease();
			if (_token != null)
			{
				_cfSessions.remove(_token, this);
			}
			final WebSocket socket = _socket;
			_socket = null;
			_unacknowledged.clear();
			closeQuietly(_channel);
			_queue.clear();
			_queue.add(CLOSED);
			return socket;
		}

		void close(int code, String reason)
		{
			final WebSocket socket;
			synchronized (this)
			{
				socket = finish();
			}
			if (socket != null)
			{
				socket.close(code, reason);
			}
		}
	}

	/**
	 * IPv4 or IPv6 address range in CIDR notation, a plain address matches only itself.
	 */
	private static final class Subnet
	{
		final byte[] _network;
		final int _prefix;

		private Subnet(byte[] network, int prefix)
		{
			_network = network;
			_prefix = prefix;
		}

		static Subnet parse(String cidr)
		{
			final int slash = cidr.indexOf('/');
			final byte[] network = InetAddress.ofLiteral(slash < 0 ? cidr : cidr.substring(0, slash)).getAddress();
			final int prefix = slash < 0 ? network.length * 8 : Integer.parseInt(cidr.substring(slash + 1));
			if ((prefix < 0) || (prefix > (network.length * 8)))
			{
				throw new IllegalArgumentException("Invalid prefix length " + prefix);
			}
			return new Subnet(network, prefix);
		}

		boolean contains(InetAddress address)
		{
			final byte[] bytes = address.getAddress();
			if (bytes.length != _network.length)
			{
				return false;
			}

			final int fullBytes = _prefix / 8;
			for (int i = 0; i < fullBytes; i++)
			{
				if (bytes[i] != _network[i])
				{
					return false;
				}
			}

			final int remainingBits = _prefix % 8;
			if (remainingBits == 0)
			{
				return true;
			}
			final int mask = (0xFF << (8 - remainingBits)) & 0xFF;
			return (bytes[fullBytes] & mask) == (_network[fullBytes] & mask);
		}
	}
}
