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
package net.sf.l2j.gameserver.model.actor.instance;

import java.util.List;
import java.util.Map;

import net.sf.l2j.Config;
import net.sf.l2j.gameserver.ai.L2CharacterAI;
import net.sf.l2j.gameserver.ai.L2NpcWalkerAI;
import net.sf.l2j.gameserver.model.L2Character;
import net.sf.l2j.gameserver.model.L2World;
import net.sf.l2j.gameserver.network.clientpackets.Say2;
import net.sf.l2j.gameserver.network.serverpackets.ChangeMoveType;
import net.sf.l2j.gameserver.network.serverpackets.CharMoveToLocation;
import net.sf.l2j.gameserver.network.serverpackets.CreatureSay;
import net.sf.l2j.gameserver.network.serverpackets.L2GameServerPacket;
import net.sf.l2j.gameserver.network.serverpackets.MoveToPawn;
import net.sf.l2j.gameserver.network.serverpackets.StopMove;
import net.sf.l2j.gameserver.network.serverpackets.TeleportToLocation;
import net.sf.l2j.gameserver.templates.L2NpcTemplate;

/**
 * This class manages some npcs can walk in the city. <br>
 * It inherits all methods from L2NpcInstance. <br><br>
 *
 * @original author Rayan RPG for L2Emu Project
 * @since 819
 */
public class L2NpcWalkerInstance extends L2NpcInstance
{
    /**
     * Constructor of L2NpcWalkerInstance (use L2Character and L2NpcInstance constructor).<BR><BR>
     * @param objectId 
     * @param template 
     */
    public L2NpcWalkerInstance(int objectId, L2NpcTemplate template)
    {
        super(objectId, template);
        setAI(initAI());
    }

    @Override
    public void broadcastPacket(L2GameServerPacket packet)
    {
        if (!(packet instanceof CharMoveToLocation || packet instanceof MoveToPawn || packet instanceof StopMove
                || packet instanceof ChangeMoveType || packet instanceof TeleportToLocation))
        {
            super.broadcastPacket(packet);
            return;
        }

        List<L2PlayableInstance> playables = L2World.getInstance().getVisiblePlayable(this);
        if (playables == null)
            return;

        for (L2PlayableInstance playable : playables)
        {
            if (playable instanceof L2PcInstance player && player.getKnownList().getKnownObjects().get(getObjectId()) == this)
                player.sendPacket(packet);
        }
    }

    @Override
	public void onSpawn()
    {
        L2CharacterAI ai = getAI();
        if (ai instanceof L2NpcWalkerAI)
        {
            L2NpcWalkerAI walkerAI = ((L2NpcWalkerAI) ai);
            walkerAI.setHomeX(getX());
            walkerAI.setHomeY(getY());
            walkerAI.setHomeZ(getZ());
        }
    }

    /**
     * Sends a chat to all _knowObjects
     * @param chat message to say
     */
    public void broadcastChat(String chat)
    {
        Map<Integer, L2PcInstance> _knownPlayers = getKnownList().getKnownPlayers();

        if (_knownPlayers == null)
        {
            if (Config.DEVELOPER)
                _log.info("broadcastChat _players == null");
            return;
        }

        //we send message to known players only!
        if (!_knownPlayers.isEmpty())
        {
            CreatureSay cs = new CreatureSay(getObjectId(), Say2.ALL, getName(), chat, false);

            for (L2PcInstance players : _knownPlayers.values())
            {
                players.sendPacket(cs);
            }
        }
    }

    /**
     * NPCs are immortal
     * @param i ignore it
     * @param attacker  ignore it
     * @param awake  ignore it
     */
    public void reduceCurrentHp(double i, L2Character attacker, boolean awake) {}

    /**
     * NPCs are immortal
     * @param killer ignore it
     * @return false
     */
    @Override
	public boolean doDie(L2Character killer)
    {
        return false;
    }

    @Override
    public L2NpcWalkerAI initAI()
    {
        return new L2NpcWalkerAI(new L2NpcWalkerAIAccessor());
    }

    private class L2NpcWalkerAIAccessor extends L2Character.AIAccessor
    {
		/**
         * AI can't be detached.
         */
        @Override
		public void detachAI() {}
    }
}
