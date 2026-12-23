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
package net.sf.l2j.util;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;

import net.sf.l2j.mmocore.IAcceptFilter;

/**
 * Formatted Forsaiken's IPv4Filter [DrHouse]
 * @author Forsaiken
 */
public class IPv4Filter implements IAcceptFilter, Runnable
{
	// Keyed by the full address, so IPv6 peers sharing the first 4 bytes do not collide
	private final Map<InetAddress, Flood> _ipFloodMap;
	
	private static final long SLEEP_TIME = 5000;
	private static final long BURST_TIME = 1000;
	private static final long BLOCK_TIME = 300000;
	
	public IPv4Filter()
	{
		_ipFloodMap = new HashMap<>();
		Thread t = new Thread(this);
		t.setDaemon(true);
		t.start();
	}
	
	protected static final class Flood
	{
		protected long lastAccess;
		
		protected int tries;
		
		Flood(long current)
		{
			lastAccess = current;
			tries = 0;
		}
	}
	
	@Override
	public boolean accept(InetAddress addr)
	{
		long current = System.currentTimeMillis();
		
		synchronized (_ipFloodMap)
		{
			Flood f = _ipFloodMap.get(addr);
			if (f == null)
			{
				_ipFloodMap.put(addr, new Flood(current));
				return true;
			}
			
			long elapsed = current - f.lastAccess;
			if (f.tries == -1)
			{
				if (elapsed < BLOCK_TIME)
					return false;
				f.tries = 0;
			}
			else if (elapsed >= BURST_TIME)
				f.tries = 0;
			else if (f.tries >= 3)
			{
				f.tries = -1;
				f.lastAccess = current;
				return false;
			}
			else
				f.tries++;

			f.lastAccess = current;
			return true;
		}
	}
	
	@Override
	public void run()
	{
		while (true)
		{
			long reference = System.currentTimeMillis() - BLOCK_TIME;
			
			synchronized (_ipFloodMap)
			{
				Iterator<Entry<InetAddress, Flood>> it = _ipFloodMap.entrySet().iterator();
				while (it.hasNext())
				{
					Flood f = it.next().getValue();
					if (f.lastAccess < reference)
					{
						it.remove();
					}
				}
			}
			
			try
			{
				Thread.sleep(SLEEP_TIME);
			}
			catch (InterruptedException e)
			{
			}
		}
	}
}
