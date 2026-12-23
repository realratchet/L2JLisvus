package custom.RuinsOfDespair;

import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import net.sf.l2j.Config;
import net.sf.l2j.L2DatabaseFactory;
import net.sf.l2j.gameserver.Announcements;
import net.sf.l2j.gameserver.GameTimeController;
import net.sf.l2j.gameserver.SevenSignsFestival;
import net.sf.l2j.gameserver.ThreadPoolManager;
import net.sf.l2j.gameserver.ai.CtrlIntention;
import net.sf.l2j.gameserver.datatables.HelperBuffTable;
import net.sf.l2j.gameserver.datatables.NpcTable;
import net.sf.l2j.gameserver.datatables.SkillTable;
import net.sf.l2j.gameserver.datatables.SpawnTable;
import net.sf.l2j.gameserver.geoengine.GeoData;
import net.sf.l2j.gameserver.handler.IVoicedCommandHandler;
import net.sf.l2j.gameserver.handler.VoicedCommandHandler;
import net.sf.l2j.gameserver.idfactory.IdFactory;
import net.sf.l2j.gameserver.instancemanager.MapRegionManager;
import net.sf.l2j.gameserver.instancemanager.MapRegionManager.TeleportWhereType;
import net.sf.l2j.gameserver.model.L2Character;
import net.sf.l2j.gameserver.model.L2Effect;
import net.sf.l2j.gameserver.model.L2Object;
import net.sf.l2j.gameserver.model.L2Skill;
import net.sf.l2j.gameserver.model.L2Spawn;
import net.sf.l2j.gameserver.model.L2Summon;
import net.sf.l2j.gameserver.model.L2World;
import net.sf.l2j.gameserver.model.Location;
import net.sf.l2j.gameserver.model.actor.instance.L2MonsterInstance;
import net.sf.l2j.gameserver.model.actor.instance.L2CubicInstance;
import net.sf.l2j.gameserver.model.actor.instance.L2NpcInstance;
import net.sf.l2j.gameserver.model.actor.instance.L2PcInstance;
import net.sf.l2j.gameserver.model.quest.L2EventScript;
import net.sf.l2j.gameserver.network.L2GameClient;
import net.sf.l2j.gameserver.network.L2GameClient.GameClientState;
import net.sf.l2j.gameserver.network.serverpackets.L2GameServerPacket;
import net.sf.l2j.gameserver.network.serverpackets.Attack;
import net.sf.l2j.gameserver.network.serverpackets.Die;
import net.sf.l2j.gameserver.network.serverpackets.MagicSkillLaunched;
import net.sf.l2j.gameserver.network.serverpackets.MagicSkillUse;
import net.sf.l2j.gameserver.network.serverpackets.NpcHtmlMessage;
import net.sf.l2j.gameserver.pathfinding.AbstractNodeLoc;
import net.sf.l2j.gameserver.pathfinding.PathFinding;
import net.sf.l2j.gameserver.skills.Stats;
import net.sf.l2j.gameserver.skills.Env;
import net.sf.l2j.gameserver.skills.funcs.FuncMul;
import net.sf.l2j.gameserver.skills.funcs.Lambda;
import net.sf.l2j.gameserver.skills.funcs.LambdaConst;
import net.sf.l2j.gameserver.skills.l2skills.L2SkillSummon;
import net.sf.l2j.gameserver.taskmanager.DecayTaskManager;
import net.sf.l2j.gameserver.templates.L2ArmorType;
import net.sf.l2j.gameserver.templates.L2HelperBuff;
import net.sf.l2j.gameserver.templates.L2NpcTemplate;
import net.sf.l2j.gameserver.templates.L2Weapon;
import net.sf.l2j.gameserver.templates.StatsSet;
import net.sf.l2j.util.Rnd;

public class RuinsOfDespair extends L2EventScript implements IVoicedCommandHandler
{
    private static final Logger LOG = Logger.getLogger(RuinsOfDespair.class.getName());
    private static final int CENTER_X = -15670, CENTER_Y = 141900, CENTER_Z = -3896;
    private static final int RADIUS_X = 14000, RADIUS_Y = 8000, DOME_HEIGHT = 6500;
    private static final int EXIT_X = -21295, EXIT_Y = 133761, EXIT_Z = -3968;
    private static final int REGISTRATION_HOUR = 11;
    private static final int MIN_REGISTERED = 1;
    private static final int MIN_ENTRY_LEVEL = 7;
    private static final String ENTRY_LEVEL_MESSAGE = "You must be at least level " + MIN_ENTRY_LEVEL + " to enter the Ruins of Despair.";
    private static final int MAX_ENTRY_WEIGHT_PENALTY = 1;
    private static final String ENTRY_WEIGHT_MESSAGE = "Reduce your weight penalty below level 2 to enter the Ruins of Despair.";
    private static final int REGISTRAR_X = -84191, REGISTRAR_Y = 244647, REGISTRAR_Z = -3730;
    private static final int REGISTRAR_MODEL = 7134;
    private static final int ARRIVAL_X = -15905, ARRIVAL_Y = 142020;
    private static final long OPT_OUT = 5 * 60 * 1000L;
    private static final long COUNTDOWN = 60 * 1000L;
    private static final long WAVE_RECOVERY = 30 * 1000L;
    private static final int CORPSE_DECAY_TIME = 30 * 1000;
    private static final long NOW_DELAY = 5000L;
    private static final long REWARD_DURATION = 2 * 60 * 1000L;
    private static final long WIPE_REWARD_DURATION = 60 * 60 * 1000L;
    private static final double ADENA_PER_POINT = 0.1;
    private static final double EXP_SP_PER_POINT = 0.05;
    private static final int WIPE_REWARD_PERCENT = 70;
    private static final long SUNRISE_PRESENTATION = 10000L;
    private static final int MAX_MONSTERS = 250;
    private static final int OPENING_MOBS_PER_PLAYER = 10;
    private static final int FINAL_WAVE = 13;
    private static final int DIFFICULTY_CAP_WAVE = 9;
    private static final int MEDIAN_LEVEL_OFFSET = 8;
    private static final long SPAWN_INTERVAL = 16000L;
    private static final int FESTIVAL_OPENING_COUNT = 16;
    private static final int[] FESTIVAL_SPAWN_WEIGHTS = {2, 4, 2, 1, 1, 1, 1, 2, 1, 1};
    private static final int MIN_SPAWN_DISTANCE = 500, MAX_SPAWN_DISTANCE = 3200;
    private static final int SPAWN_GRID_STEP = 512;
    private static final int RESURRECTION_VISUAL = 1016;
    private static final int RESURRECTION_SPAWN_TIME = 1000;
    private static final long CONTACT_TIMEOUT = 30000L;
    private static final int TELEPORT_VISUAL = 4222;
    private static final int TELEPORT_CAST_TIME = 500;
    private static final int PLAYER_TELEPORT_DELAY = TELEPORT_CAST_TIME + 500;
    private static final int INTRUDER_CURSE = 4515;
    private static final long INTRUDER_EXECUTION_DELAY = 800L;
    private static final double KILL_MP_RESTORE = 0.01;
    private static final double OVERHIT_MP_RESTORE = 0.025;
    private static final int MAX_WAVE_BUFF_COUNT = 3;
    private static final int WAVE_CUBIC_CHANCE = 15;
    // Skill levels offered by the highest clan hall support function (support9.htm).
    // Exclude Decrease Weight, Mental Shield and Resist Shock: wave monsters have no crowd control skills.
    private static final int[] CLAN_HALL_BUFF_LEVELS = {2, 0, 3, 3, 0, 6, 6, 2, 0, 6, 2, 6, 4, 3, 3, 2, 3, 3, 3};
    private static final int[] POTIONS = {1539, 728};
    private static final int[] ENCHANTS = {955, 955, 951, 947, 729, 959};
    private static final String TOPIC = "ruinsOfDespair";
    private static final String PLUGIN_TOPIC = "requiredPlugin";
    private static final String PLUGIN_ID = "ruins-of-despair";
    private static final long PLUGIN_REFRESH = 30000L;
    private static RuinsOfDespair instance;

    // The arena also runs without the optional bot jar. Share snapshots, never the
    // mutable wave list or the event lock, with the independent AI tick threads.
    private static final class BotIntegration
    {
        Predicate<L2PcInstance> managed = player -> false;
        Consumer<Map<L2PcInstance, List<? extends L2NpcInstance>>> publish = snapshot -> {};

        @SuppressWarnings("unchecked")
        BotIntegration()
        {
            try
            {
                Object bridge = Class.forName("lisvus.bots.BotArena").getConstructor().newInstance();
                publish = (Consumer<Map<L2PcInstance, List<? extends L2NpcInstance>>>) bridge;
                managed = (Predicate<L2PcInstance>) bridge;
                LOG.info("Ruins of Despair: managed bot participation enabled.");
            }
            catch (ClassNotFoundException ignored) {}
            catch (ReflectiveOperationException | ClassCastException e)
            {
                LOG.log(Level.WARNING, "Ruins of Despair: bot integration unavailable", e);
            }
        }
    }

    private static final BotIntegration BOTS = new BotIntegration();

    private enum Phase { IDLE, OPT_OUT, COUNTDOWN, WAVE, REWARDS }
    private enum TravelKind { ENTRY, RETURN, EXIT }
    private enum Variant { NORMAL, SWIFT, TANK }
    private enum Role { MELEE, ARCHER, MAGE }
    private record MonsterModel(L2NpcTemplate appearance, Role role, int spellId) {}
    private record TemplateKey(MonsterModel model, int level, Variant variant) {}
    private record WaveTemplate(L2NpcTemplate npc, int runSpeed, int walkSpeed, int attackSpeed) {}
    private record FestivalProfile(double hp, double pAtk, double pDef, double mAtk, double mDef, double pAtkSpd, double mAtkSpd) {}
    private record RewardAmounts(long exp, int sp, int adena) {}
    private record ArenaReward(int rank, RewardAmounts amounts) {}
    private record WipeReward(int playerId, ArenaReward reward, int completedWaves, long expires) {}
    private record IslandClaim(String key, RewardAmounts amounts, boolean sunrise) {}
    private record ArenaClock(long day, int hour, int minute)
    {
        long registrationDay()
        {
            return hour >= REGISTRATION_HOUR ? day + GameTimeController.SECONDS_PER_IG_DAY : -1;
        }
    }
    private record SpawnCell(int x, int y) {}
    private record SpawnOptions(Location anchor, List<Location> covered, List<Location> open) {}
    private record SpawnPlan(List<List<Location>> groups, boolean visibleFallback) {}
    private record TeleportDestination(L2Character target, Location point) {}
    private record PlayerTravel(L2PcInstance player, Location destination, TravelKind kind) {}
    private static final class Intrusion
    {
        final L2PcInstance player;
        final L2MonsterInstance executioner;
        boolean manualParalysis;
        boolean manualPetrification;

        Intrusion(L2PcInstance player, L2MonsterInstance executioner)
        {
            this.player = player;
            this.executioner = executioner;
        }
    }

    private static class Participant
    {
        final L2PcInstance player;
        boolean alive = true;
        boolean diedInArena;
        boolean recovering;
        double damage;
        double waveStartDamage;
        final Set<L2Effect> supportEffects = new HashSet<>();
        L2CubicInstance supportCubic;

        Participant(L2PcInstance player)
        {
            this.player = player;
        }
    }

    private final Map<Integer, Participant> participants = new HashMap<>();
    private final Map<Integer, Intrusion> intrusions = new HashMap<>();
    private final Set<Integer> optedOut = new HashSet<>();
    private final Set<L2Spawn> suspendedSpawns = new HashSet<>();
    private final Map<SpawnCell, SpawnOptions> arenaSpawnOptions = new HashMap<>();
    private List<Location> arenaSpawnPoints = List.of();
    private final List<WaveMonster> monsters = new ArrayList<>();
    private final Set<WaveMonster> corpses = new HashSet<>();
    private final Set<L2PcInstance> viewers = new HashSet<>();
    private final Map<L2PcInstance, L2GameClient> pluginRecipients = new HashMap<>();
    private final String pluginPayload;
    private long nextPluginRefresh;
    private final Map<Integer, ArenaReward> winners = new HashMap<>();
    private final Map<Integer, Long> islandRegistrations = new HashMap<>();
    private final Map<Integer, Location> islandReturns = new HashMap<>();
    private final Map<Integer, List<IslandClaim>> islandClaims = new HashMap<>();
    private final Set<Integer> islandParticipants = new HashSet<>();
    private final Map<Integer, PlayerTravel> pendingTravel = new HashMap<>();
    private final Set<Integer> claimed = new HashSet<>();
    private final List<WipeReward> pendingWipeRewards = new ArrayList<>();
    private final Map<TemplateKey, WaveTemplate> templates = new HashMap<>();
    private final Map<Role, List<MonsterModel>> modelsByRole = new EnumMap<>(Role.class);
    private final List<Role> pendingRoles = new ArrayList<>();
    private final Map<Integer, L2NpcTemplate> levelStats = new HashMap<>();
    private final List<FestivalProfile> festivalProfiles = new ArrayList<>();
    private final List<L2Skill> waveSupportBuffs = new ArrayList<>();
    private final ScheduledFuture<?> timer;
    private Phase phase = Phase.IDLE;
    private long deadline;
    private long dawnUntil;
    private long countdownDuration = COUNTDOWN;
    private long lastEventDay = -1;
    private long eventStartTime;
    private boolean ignoreTimeRestrictions;
    private boolean islandRun;
    private boolean islandArrivalStarted;
    private int originalMedianLevel;
    private int wave;
    private int completedWaves;
    private int waveLevel;
    private int waveSize;
    private int waveSpawned;
    private int defeatedUndead;
    private int openingWaveSize;
    private int openingActiveLimit;
    private double festivalOpeningLoad;
    private long nextSpawnTime;
    private final List<RewardNpc> rewardNpcs = new ArrayList<>();
    private final RegistrarNpc registrar;
    private String rankings = "";

    public static synchronized void main(String[] args)
    {
        if (instance == null)
            instance = new RuinsOfDespair();
    }

    private RuinsOfDespair()
    {
        super(-1, "RuinsOfDespair", "custom");
        pluginPayload = readPluginPayload();
        loadMonsterModels();
        loadFestivalProfiles();
        for (int i = 0; i < CLAN_HALL_BUFF_LEVELS.length; i++)
        {
            if (CLAN_HALL_BUFF_LEVELS[i] == 0)
                continue;
            L2Skill skill = SkillTable.getInstance().getInfo(4342 + i, CLAN_HALL_BUFF_LEVELS[i]);
            if (skill != null)
                waveSupportBuffs.add(skill);
        }
        for (Role role : Role.values())
            for (Variant variant : Variant.values())
                monsterTemplate(modelsByRole.get(role).get(0), 1, variant, festivalProfiles.get(0), 1);
        rewardTemplate();
        resurrectionTemplate();
        loadIslandData();
        if (hasArenaGeodata())
            prepareSpawnOptions();
        registrar = new RegistrarNpc();
        registrar.setHeading(40960);
        registrar.spawnMe(REGISTRAR_X, REGISTRAR_Y, REGISTRAR_Z);
        VoicedCommandHandler.getInstance().registerVoicedCommandHandler(this);
        timer = ThreadPoolManager.getInstance().scheduleGeneralAtFixedRate(this::tick, 1000, 1000);
        LOG.info("Ruins of Despair: survival arena initialized with " + modelsByRole.get(Role.MELEE).size() + " melee, "
            + modelsByRole.get(Role.ARCHER).size() + " archer and " + modelsByRole.get(Role.MAGE).size() + " mage models and " + FINAL_WAVE + " waves until sunrise. "
            + OPENING_MOBS_PER_PLAYER + " opening undead per player, staggered every " + SPAWN_INTERVAL / 1000 + " seconds. "
            + WIPE_REWARD_PERCENT + "% wipe rewards scaled by damage score and completed waves, no rewards before clearing wave one, point-based rewards with server rates, 30-second recovery with 5x regeneration, and resurrection on event end. "
            + "Level-only titles, summon targeting, 0.5 expected opening-wave supply drops, model-relative animation speeds, 30-second contact teleport, kill-gated rewards and intruder execution. Wave " + FINAL_WAVE
            + " reaches " + String.format(java.util.Locale.ROOT, "%.2f", difficultyForWave(FINAL_WAVE)) + "x opening difficulty, target level "
            + String.format(java.util.Locale.ROOT, "%+d", waveLevelFor(50, difficultyForWave(FINAL_WAVE)) - 50) + " relative to the original median and " + variantChance(FINAL_WAVE) + "% special undead. "
            + "Potion-only supplies, 1% MP per kill (2.5% on overhit), 1 to " + MAX_WAVE_BUFF_COUNT + " random combat buffs scaling from level 1 to maximum with clan hall effects from " + waveSupportBuffs.size() + " clan hall skills and " + WAVE_CUBIC_CHANCE + "% newbie helper cubic chance per wave. "
            + "GM .despair complete clears the active wave and splits its score among survivors; .despair win clears all remaining waves. "
            + "Survival Keepers spawn beside each survivor for two minutes at sunrise. "
            + "Talking Island dark elf registrar opens at 11 AM; one or more registrants enter at midnight once per game day, with five minutes to prepare. Entry requires level " + MIN_ENTRY_LEVEL + " or higher and weight penalty below level 2. GM .despair ignoretime toggles immediate test registration with the same preparation period. Required L2JS plugin supplied by the server. "
            + (hasArenaGeodata() ? "NPC pathfinding enabled, player geodata disabled." : "Unavailable: requires NPC pathfinding, arena geodata and disabled player geodata."));
    }

    private String readPluginPayload()
    {
        try
        {
            String source = Files.readString(getScriptFile().toPath().resolveSibling(PLUGIN_ID + ".l2plugin.js"));
            if (source.isBlank() || source.chars().anyMatch(c -> c < 32 && c != '\r' && c != '\n' && c != '\t'))
                throw new IllegalStateException("Invalid Ruins of Despair client plugin source");
            String payload = pluginPayload(source);
            if (payload.length() > 30000)
                throw new IllegalStateException("Ruins of Despair client plugin exceeds packet capacity");
            return payload;
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Could not load Ruins of Despair client plugin", e);
        }
    }

    private static String pluginPayload(String source)
    {
        return "{\"id\":\"" + PLUGIN_ID + "\",\"source\":\"" + source.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") + "\"}";
    }

    private void publishRequiredPlugin(long now)
    {
        if (!hasArenaGeodata())
        {
            revokeRequiredPlugin();
            return;
        }
        boolean refresh = now >= nextPluginRefresh;
        if (refresh)
            nextPluginRefresh = now + PLUGIN_REFRESH;
        Set<L2PcInstance> connected = new HashSet<>();
        for (L2PcInstance player : L2World.getInstance().getAllPlayers())
        {
            L2GameClient client = player.getClient();
            if (client == null || client.getState() != GameClientState.IN_GAME || !browser(player))
                continue;
            connected.add(player);
            if (pluginRecipients.put(player, client) != client || refresh)
                player.sendPacket(new PluginEvent(PLUGIN_TOPIC, pluginPayload));
        }
        pluginRecipients.keySet().retainAll(connected);
    }

    private void revokeRequiredPlugin()
    {
        for (Map.Entry<L2PcInstance, L2GameClient> recipient : pluginRecipients.entrySet())
        {
            L2PcInstance player = recipient.getKey();
            if (player.getClient() == recipient.getValue() && browser(player))
                player.sendPacket(new PluginEvent(PLUGIN_TOPIC, pluginPayload("")));
        }
        pluginRecipients.clear();
    }

    private static double perimeterDistance(int x, int y, int margin)
    {
        return Math.hypot((double) (x - CENTER_X) / (RADIUS_X + margin), (double) (y - CENTER_Y) / (RADIUS_Y + margin));
    }

    private static boolean inside(int x, int y, int z, int margin)
    {
        return Math.abs(z - CENTER_Z) < 1200 && perimeterDistance(x, y, margin) <= 1;
    }

    private static boolean inside(L2Object object)
    {
        return inside(object.getX(), object.getY(), object.getZ(), 0);
    }

    private static boolean hasArenaGeodata()
    {
        if (Config.PATHFINDING <= 0 || Config.PLAYER_GEODATA)
            return false;

        GeoData geo = GeoData.getInstance();
        return geo.hasGeo(CENTER_X, CENTER_Y)
            && geo.hasGeo(CENTER_X - RADIUS_X, CENTER_Y)
            && geo.hasGeo(CENTER_X + RADIUS_X, CENTER_Y)
            && geo.hasGeo(CENTER_X, CENTER_Y - RADIUS_Y)
            && geo.hasGeo(CENTER_X, CENTER_Y + RADIUS_Y);
    }

    private static boolean online(L2PcInstance player)
    {
        var client = player.getClient();
        return player.isOnline() && client != null && !player.inOfflineMode()
            && (!client.isDetached() || BOTS.managed.test(player));
    }

    private static boolean browser(L2PcInstance player)
    {
        var client = player.getClient();
        return client != null && !client.isDetached() && client.getConnection() != null
            && client.getConnection().isWebSocket() && online(player);
    }

    private boolean eligible(L2PcInstance player)
    {
        return online(player) && !player.isDead() && (player.getEvent() == null || player.getEvent() == this);
    }

    private static String entryRestriction(L2PcInstance player)
    {
        if (player.getLevel() < MIN_ENTRY_LEVEL)
            return ENTRY_LEVEL_MESSAGE;
        return player.getWeightPenalty() > MAX_ENTRY_WEIGHT_PENALTY ? ENTRY_WEIGHT_MESSAGE : null;
    }

    private void exit(L2PcInstance player)
    {
        queueTeleport(player, new Location(EXIT_X, EXIT_Y, GeoData.getInstance().getHeight(EXIT_X, EXIT_Y, EXIT_Z)), TravelKind.EXIT);
    }

    private static void playTeleportEffect(L2Character character)
    {
        character.broadcastPacket(new MagicSkillUse(character, character, TELEPORT_VISUAL, 1, TELEPORT_CAST_TIME, 0));
        character.broadcastPacket(new MagicSkillLaunched(character, TELEPORT_VISUAL, 1));
    }

    private void queueTeleport(L2PcInstance player, Location destination, TravelKind kind)
    {
        PlayerTravel travel = new PlayerTravel(player, destination, kind);
        if (pendingTravel.putIfAbsent(player.getObjectId(), travel) != null)
            return;
        player.stopMove(null);
        player.abortAttack();
        player.abortCast();
        playTeleportEffect(player);
        ThreadPoolManager.getInstance().scheduleGeneral(() -> completePlayerTravel(travel), PLAYER_TELEPORT_DELAY);
    }

    private synchronized void completePlayerTravel(PlayerTravel travel)
    {
        L2PcInstance player = travel.player();
        int id = player.getObjectId();
        if (pendingTravel.get(id) != travel)
            return;
        pendingTravel.remove(id);
        Location destination = travel.destination();
        switch (travel.kind())
        {
            case ENTRY:
                String restriction = entryRestriction(player);
                if (phase != Phase.OPT_OUT || !islandParticipants.contains(id) || !canTravel(player) || restriction != null)
                {
                    islandParticipants.remove(id);
                    if (online(player) && restriction != null)
                        player.sendMessage(restriction);
                    return;
                }
                participants.put(id, new Participant(player));
                player.teleToLocation(destination, false);
                if (!islandArrivalStarted)
                {
                    islandArrivalStarted = true;
                    if (countdownDuration == COUNTDOWN)
                        deadline = System.currentTimeMillis() + OPT_OUT;
                }
                return;
            case RETURN:
                if (islandParticipants.contains(id) || islandReturns.get(id) != destination || !canTravel(player))
                    return;
                player.setHeading(destination.getHeading());
                player.teleToLocation(destination, false);
                player.sendMessage("You have returned from the Ruins of Despair.");
                player.store();
                if (storeIslandData("t:" + id, null))
                    islandReturns.remove(id);
                return;
            case EXIT:
                if (online(player) && player.isVisible() && !player.isDead() && !player.isTeleporting())
                    player.teleToLocation(destination, false);
                return;
        }
    }

    private static void announce(String message)
    {
        Announcements.getInstance().announceToAll("Ruins of Despair: " + message);
        LOG.info("Ruins of Despair: " + message);
    }

    private static ArenaClock arenaClock()
    {
        return arenaClock(System.currentTimeMillis(), GameTimeController.getInstance().getGameTicks());
    }

    private static ArenaClock arenaClock(long now, int ticks)
    {
        int elapsedTicks = Math.floorMod(ticks, GameTimeController.TICKS_PER_IG_DAY);
        long elapsed = (long) elapsedTicks * GameTimeController.MILLIS_IN_TICK;
        int minutes = elapsedTicks / GameTimeController.MILLIS_IN_TICK;
        return new ArenaClock(Math.round((now - elapsed) / 1000.0), minutes / 60, minutes % 60);
    }

    private void loadIslandData()
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
            PreparedStatement statement = con.prepareStatement("SELECT var,value FROM quest_global_data WHERE quest_name=?"))
        {
            statement.setString(1, getName());
            try (ResultSet rs = statement.executeQuery())
            {
                while (rs.next())
                {
                    String key = rs.getString(1), value = rs.getString(2);
                    if ("lastDay".equals(key))
                        lastEventDay = Long.parseLong(value);
                    else if (key.startsWith("r:"))
                        islandRegistrations.put(Integer.parseInt(key.substring(2)), Long.parseLong(value));
                    else if (key.startsWith("t:"))
                    {
                        String[] position = value.split(",");
                        islandReturns.put(Integer.parseInt(key.substring(2)), new Location(Integer.parseInt(position[0]),
                            Integer.parseInt(position[1]), Integer.parseInt(position[2]), Integer.parseInt(position[3])));
                    }
                    else if (key.startsWith("c:"))
                    {
                        int id = Integer.parseInt(key.split(":")[1]);
                        String[] amounts = value.split(",");
                        IslandClaim claim = new IslandClaim(key, new RewardAmounts(Long.parseLong(amounts[0]), Integer.parseInt(amounts[1]),
                            Integer.parseInt(amounts[2])), Boolean.parseBoolean(amounts[3]));
                        islandClaims.computeIfAbsent(id, ignored -> new ArrayList<>()).add(claim);
                    }
                }
            }
        }
        catch (SQLException | RuntimeException e)
        {
            throw new IllegalStateException("Could not load Ruins of Despair registration and return data", e);
        }
    }

    private boolean storeIslandData(String key, String value)
    {
        String sql = value == null ? "DELETE FROM quest_global_data WHERE quest_name=? AND var=?"
            : "REPLACE INTO quest_global_data (quest_name,var,value) VALUES (?,?,?)";
        try (Connection con = L2DatabaseFactory.getInstance().getConnection(); PreparedStatement statement = con.prepareStatement(sql))
        {
            statement.setString(1, getName());
            statement.setString(2, key);
            if (value != null)
                statement.setString(3, value);
            statement.executeUpdate();
            return true;
        }
        catch (SQLException e)
        {
            LOG.log(Level.WARNING, "Failed to store Ruins of Despair data for " + key, e);
            return false;
        }
    }

    private static boolean canTravel(L2PcInstance player)
    {
        return player != null && online(player) && player.isVisible() && !player.isDead() && !player.isTeleporting() && player.getEvent() == null
            && !player.isInOlympiadMode() && !player.isInStoreMode();
    }

    private static boolean canEnterFromIsland(L2PcInstance player)
    {
        return canTravel(player) && entryRestriction(player) == null;
    }

    private void processIslandSchedule()
    {
        ArenaClock clock = arenaClock();
        long day = clock.day();
        List<L2PcInstance> travellers = new ArrayList<>();
        List<Integer> due = new ArrayList<>();
        for (Map.Entry<Integer, Long> registration : islandRegistrations.entrySet())
        {
            if (registration.getValue() > day)
                continue;
            int id = registration.getKey();
            due.add(id);
            L2PcInstance player = L2World.getInstance().getPlayer(id);
            if (registration.getValue() == day && (ignoreTimeRestrictions || clock.hour() == 0 && lastEventDay != day)
                && phase == Phase.IDLE && canEnterFromIsland(player) && !islandReturns.containsKey(id))
                travellers.add(player);
            else if (player != null && online(player))
            {
                String restriction = entryRestriction(player);
                player.sendMessage(restriction == null ? "You could not join this night's Ruins of Despair event." : restriction);
            }
        }
        if (travellers.size() >= MIN_REGISTERED)
            start(false, travellers);
        else
            for (L2PcInstance player : travellers)
                player.sendMessage("There were not enough registered players to start the event.");
        for (int id : due)
            if (storeIslandData("r:" + id, null))
                islandRegistrations.remove(id);
    }

    private void processIslandReturns()
    {
        Iterator<Map.Entry<Integer, Location>> iterator = islandReturns.entrySet().iterator();
        while (iterator.hasNext())
        {
            Map.Entry<Integer, Location> entry = iterator.next();
            if (islandParticipants.contains(entry.getKey()) || pendingTravel.containsKey(entry.getKey()))
                continue;
            L2PcInstance player = L2World.getInstance().getPlayer(entry.getKey());
            if (!canTravel(player))
                continue;
            Location origin = entry.getValue();
            if (player.getX() != origin.getX() || player.getY() != origin.getY() || Math.abs(player.getZ() - origin.getZ()) > 10)
            {
                queueTeleport(player, origin, TravelKind.RETURN);
                continue;
            }
            player.store();
            if (storeIslandData("t:" + entry.getKey(), null))
                iterator.remove();
        }
    }

    private boolean admitIslandPlayer(L2PcInstance player)
    {
        if (!canEnterFromIsland(player) || islandReturns.containsKey(player.getObjectId()) || optedOut.contains(player.getObjectId())
            || pendingTravel.containsKey(player.getObjectId()))
        {
            if (player != null && online(player))
            {
                String restriction = entryRestriction(player);
                if (restriction != null)
                    player.sendMessage(restriction);
            }
            return false;
        }
        int id = player.getObjectId();
        Location origin = new Location(player.getX(), player.getY(), player.getZ(), player.getHeading());
        String position = origin.getX() + "," + origin.getY() + "," + origin.getZ() + "," + origin.getHeading();
        if (!storeIslandData("t:" + id, position))
        {
            player.sendMessage("Your return location could not be saved. You were not teleported.");
            return false;
        }
        islandReturns.put(id, origin);
        islandParticipants.add(id);
        queueTeleport(player, new Location(ARRIVAL_X, ARRIVAL_Y, GeoData.getInstance().getHeight(ARRIVAL_X, ARRIVAL_Y, CENTER_Z)), TravelKind.ENTRY);
        return true;
    }

    private synchronized void start(boolean now, List<L2PcInstance> travellers)
    {
        if (phase != Phase.IDLE)
            return;
        if (!hasArenaGeodata())
        {
            LOG.warning("Ruins of Despair: skipped because NPC pathfinding or arena geodata is unavailable, or player geodata is enabled.");
            for (L2PcInstance player : travellers)
                player.sendMessage("The Ruins of Despair arena is unavailable.");
            return;
        }

        templates.clear();
        if (arenaSpawnOptions.isEmpty())
            prepareSpawnOptions();
        phase = Phase.OPT_OUT;
        long preparationDuration = now ? NOW_DELAY : OPT_OUT;
        countdownDuration = now ? NOW_DELAY : COUNTDOWN;
        deadline = System.currentTimeMillis() + preparationDuration;
        wave = completedWaves = waveLevel = waveSize = waveSpawned = 0;
        originalMedianLevel = 0;
        defeatedUndead = 0;
        openingWaveSize = openingActiveLimit = 0;
        festivalOpeningLoad = 0;
        nextSpawnTime = 0;
        dawnUntil = 0;
        participants.clear();
        islandParticipants.clear();
        islandRun = !travellers.isEmpty();
        islandArrivalStarted = false;
        optedOut.clear();
        winners.clear();
        claimed.clear();
        rankings = "";
        setEventState(EventState.REGISTER);
        try
        {
            suspendSpawns();
            long day = arenaClock().day();
            if (!storeIslandData("lastDay", Long.toString(day)))
                throw new IllegalStateException("Could not record the arena's game day");
            lastEventDay = day;
            eventStartTime = System.currentTimeMillis();
            for (L2PcInstance player : travellers)
                admitIslandPlayer(player);
            if (!travellers.isEmpty() && islandParticipants.isEmpty())
            {
                finish(false);
                return;
            }
            announce("The ruins are sealed. You have " + preparationDuration / 1000 + " seconds to leave or enter the survival arena.");
        }
        catch (RuntimeException e)
        {
            LOG.log(Level.SEVERE, "Could not seal Ruins of Despair", e);
            finish(false);
        }
    }

    private void suspendSpawns()
    {
        for (Set<L2Spawn> spawns : SpawnTable.getInstance().getSpawnTable().values())
        {
            for (L2Spawn spawn : spawns)
            {
                if (!inside(spawn.getLocX(), spawn.getLocY(), spawn.getLocZ(), 0))
                    continue;

                spawn.stopRespawn();
                suspendedSpawns.add(spawn);
            }
        }

        for (L2Object object : L2World.getInstance().getAllVisibleObjects())
        {
            if (object instanceof L2NpcInstance npc && npc.isVisible() && suspendedSpawns.contains(npc.getSpawn()))
                npc.deleteMe();
        }

        if (suspendedSpawns.isEmpty())
            throw new IllegalStateException("No spawn points found in the ruins.");

        LOG.info("Ruins of Despair: suspended " + suspendedSpawns.size() + " spawn records.");
    }

    private synchronized void tick()
    {
        try
        {
            long now = System.currentTimeMillis();
            publishRequiredPlugin(now);
            payWipeRewards(now);
            processIslandReturns();
            processIslandSchedule();
            if (dawnUntil != 0 && now >= dawnUntil)
                clearViewers();
            if (phase == Phase.IDLE)
                return;

            if (phase == Phase.REWARDS)
            {
                if (now >= deadline)
                    finish(false);
                else
                    updateBots();
                return;
            }

            if (!hasArenaGeodata())
            {
                finish(false);
                return;
            }

            updateParticipants();

            if (phase == Phase.OPT_OUT && participants.isEmpty() && !hasPendingAdmissions())
            {
                finish(false);
                return;
            }

            if (phase == Phase.OPT_OUT && now >= deadline && !hasPendingAdmissions())
            {
                originalMedianLevel = participantMedianLevel();
                for (Participant entry : participants.values())
                {
                    registerPlayer(entry.player);
                    entry.player.setEventTeam(1);
                    entry.player.setCurrentHpMp(entry.player.getMaxHp(), entry.player.getMaxMp());
                    entry.player.setCurrentCp(entry.player.getMaxCp());
                    entry.player.broadcastUserInfo();
                }
                setEventState(EventState.STARTED);
                phase = Phase.COUNTDOWN;
                deadline = now + countdownDuration;
                announce("The siege begins in " + countdownDuration / 1000 + " seconds. " + participants.size()
                    + " survivors remain at median level " + originalMedianLevel + ". Clear all " + FINAL_WAVE + " waves to reach sunrise.");
            }

            if (phase == Phase.COUNTDOWN && now >= deadline)
            {
                if (living().isEmpty())
                    finish(wave > 0);
                else
                    spawnWave();
            }

            if (phase == Phase.WAVE)
            {
                List<Participant> living = living();
                for (WaveMonster mob : new ArrayList<>(monsters))
                {
                    if (mob.isDead())
                    {
                        monsters.remove(mob);
                        if (!living.isEmpty() && Rnd.get() < supplyDropChance())
                            dropSupplies(mob);
                    }
                }
                if (living.isEmpty())
                {
                    finish(true);
                    return;
                }
                if (monsters.isEmpty() && waveSpawned >= waveSize)
                {
                    completedWaves = wave;
                    if (wave == FINAL_WAVE)
                    {
                        finish(true, true);
                        return;
                    }
                    beginRecovery(living, now);
                }
                else
                {
                    for (WaveMonster mob : monsters)
                        mob.pursue(living);
                    spawnPendingMonsters(living, now);
                }
            }

            if (phase == Phase.COUNTDOWN && living().isEmpty())
            {
                finish(wave > 0);
                return;
            }

            updateBots();
            sendState();
            if (phase == Phase.COUNTDOWN && (deadline - now) / 1000 % 15 == 0)
                for (Participant entry : living())
                    entry.player.sendMessage("Ruins of Despair: " + Math.max(0, (deadline - now + 999) / 1000)
                        + " seconds until " + (wave == 0 ? "the first" : "the next") + " wave.");
        }
        catch (RuntimeException e)
        {
            LOG.log(Level.SEVERE, "Ruins of Despair event failed", e);
            finish(false);
        }
    }

    private void updateBots()
    {
        Map<L2PcInstance, List<? extends L2NpcInstance>> snapshot = new HashMap<>();
        List<WaveMonster> waveTargets = phase == Phase.WAVE
            ? monsters.stream().filter(mob -> !mob.isDead() && inside(mob)).toList() : List.of();
        for (Participant entry : participants.values())
        {
            L2PcInstance player = entry.player;
            if (!BOTS.managed.test(player) || !inside(player))
                continue;
            int id = player.getObjectId();
            if (phase == Phase.REWARDS)
            {
                if (winners.containsKey(id) && !claimed.contains(id))
                    rewardNpcs.stream().min(Comparator.comparingDouble(player::getDistanceSq))
                        .ifPresent(keeper -> snapshot.put(player, List.of(keeper)));
            }
            else if (phase != Phase.IDLE && (entry.alive || entry.diedInArena))
                snapshot.put(player, entry.alive ? waveTargets : List.of());
        }
        BOTS.publish.accept(Map.copyOf(snapshot));
    }

    private void updateParticipants()
    {
        if (phase == Phase.OPT_OUT)
        {
            boolean returnIneligibleTravellers = false;
            for (L2PcInstance player : L2World.getInstance().getAllPlayers())
            {
                int id = player.getObjectId();
                if (!eligible(player) || !inside(player) || optedOut.contains(id) || pendingTravel.containsKey(id))
                    continue;
                String restriction = entryRestriction(player);
                if (restriction != null)
                {
                    participants.remove(id);
                    if (islandParticipants.remove(id))
                    {
                        player.sendMessage(restriction);
                        returnIneligibleTravellers = true;
                    }
                    else if (!player.isTeleporting() && player.isVisible() && !islandReturns.containsKey(id))
                    {
                        player.sendMessage(restriction);
                        exit(player);
                    }
                    continue;
                }
                participants.computeIfAbsent(id, ignored -> new Participant(player));
            }

            participants.values().removeIf(entry -> {
                if (eligible(entry.player) && inside(entry.player))
                    return false;
                if (islandParticipants.remove(entry.player.getObjectId()))
                    optedOut.add(entry.player.getObjectId());
                return true;
            });
            if (returnIneligibleTravellers)
                processIslandReturns();
            return;
        }

        for (Participant entry : participants.values())
        {
            if (!entry.alive)
            {
                if (entry.diedInArena)
                {
                    L2PcInstance player = L2World.getInstance().getPlayer(entry.player.getObjectId());
                    if (player != null && (!player.isDead() || !inside(player) || player.isTeleporting() || player.isPendingRevive()))
                    {
                        entry.diedInArena = false;
                        if (!player.isDead() && inside(player) && !player.isTeleporting())
                            exit(player);
                    }
                }
                continue;
            }
            L2PcInstance player = entry.player;
            if (!eligible(player) || player.getEvent() != this)
                eliminate(entry);
            else if (!inside(player))
            {
                eliminate(entry);
                player.sendMessage("You have left the survival arena.");
                exit(player);
            }
        }

        for (L2PcInstance player : L2World.getInstance().getAllPlayers())
        {
            if (isIntruder(player) && !intrusions.containsKey(player.getObjectId()))
                punishIntruder(player);
        }
    }

    private boolean hasPendingAdmissions()
    {
        return pendingTravel.values().stream().anyMatch(travel -> travel.kind() == TravelKind.ENTRY);
    }

    private boolean isIntruder(L2PcInstance player)
    {
        Participant entry = participants.get(player.getObjectId());
        return (phase == Phase.COUNTDOWN || phase == Phase.WAVE) && online(player) && player.isVisible()
            && !player.isDead() && !player.isTeleporting() && inside(player) && (entry == null || !entry.alive)
            && !pendingTravel.containsKey(player.getObjectId());
    }

    private static Location executionPoint(L2PcInstance player, L2MonsterInstance executioner)
    {
        GeoData geo = GeoData.getInstance();
        int px = player.getX(), py = player.getY(), pz = player.getZ();
        int radius = Math.max(80, (int) Math.ceil(player.getCollisionRadius() + executioner.getCollisionRadius() + 24));
        double start = Rnd.get() * Math.PI * 2;
        for (int i = 0; i < 12; i++)
        {
            double angle = start + i * Math.PI / 6;
            int x = px + (int) Math.round(Math.cos(angle) * radius);
            int y = py + (int) Math.round(Math.sin(angle) * radius);
            if (!geo.hasGeo(x, y))
                continue;
            int z = geo.getHeight(x, y, pz);
            if (Math.abs(z - pz) <= 128 && inside(x, y, z, 0) && geo.canMove(x, y, z, px, py, pz))
                return new Location(x, y, z);
        }
        return new Location(px, py, geo.getHeight(px, py, pz));
    }

    private void punishIntruder(L2PcInstance player)
    {
        List<MonsterModel> melee = modelsByRole.get(Role.MELEE);
        L2NpcTemplate appearance = melee.get(Rnd.get(melee.size())).appearance();
        int level = Math.max(1, Math.min(80, player.getLevel()));
        L2NpcTemplate template = new L2NpcTemplate(template(appearance, appearance, level, appearance.name, "Lv. " + level, "L2Monster"));
        L2MonsterInstance executioner = new L2MonsterInstance(IdFactory.getInstance().getNextId(), template);
        executioner.setMustRewardExpSp(false);
        executioner.setIsInvul(true);
        executioner.disableCoreAI(true);
        Intrusion intrusion = new Intrusion(player, executioner);
        intrusions.put(player.getObjectId(), intrusion);

        try
        {
            Location point = executionPoint(player, executioner);
            executioner.setHeading(net.sf.l2j.gameserver.util.Util.calculateHeadingFrom(point.getX(), point.getY(), player.getX(), player.getY()));
            executioner.spawnMe(point.getX(), point.getY(), point.getZ());
            player.setProtection(false);
            L2Skill curse = SkillTable.getInstance().getInfo(INTRUDER_CURSE, 1);
            if (curse.getEffects(executioner, player, false).length == 0)
            {
                if (!player.isParalyzed())
                {
                    intrusion.manualParalysis = true;
                    player.startParalyze();
                }
                if ((player.getAbnormalEffect() & L2Character.ABNORMAL_EFFECT_HOLD_2) == 0)
                {
                    intrusion.manualPetrification = true;
                    player.startAbnormalEffect(L2Character.ABNORMAL_EFFECT_HOLD_2);
                }
            }
            player.sendMessage("The ruins are sealed. Unauthorized entry has invoked the guardian's curse.");
            ThreadPoolManager.getInstance().scheduleGeneral(() -> executeIntruder(intrusion), INTRUDER_EXECUTION_DELAY);
        }
        catch (RuntimeException e)
        {
            LOG.log(Level.WARNING, "Ruins of Despair: could not punish intruder " + player.getName(), e);
            clearIntrusion(intrusion);
        }
    }

    private synchronized void executeIntruder(Intrusion intrusion)
    {
        L2PcInstance player = intrusion.player;
        L2MonsterInstance executioner = intrusion.executioner;
        if (intrusions.get(player.getObjectId()) != intrusion)
            return;
        if (!isIntruder(player) || L2World.getInstance().getPlayer(player.getObjectId()) != player)
        {
            clearIntrusion(intrusion);
            return;
        }
        try
        {
            Attack attack = new Attack(executioner, false, 0);
            int damage = Math.max(1, (int) Math.ceil(player.getCurrentHp() + player.getCurrentCp()));
            attack.addHit(player, damage, false, true, false);
            executioner.broadcastPacket(attack);
            if (player.doDie(executioner))
                LOG.info("Ruins of Despair: executed intruder " + player.getName() + ".");
        }
        finally
        {
            removeIntruderCurse(intrusion);
            ThreadPoolManager.getInstance().scheduleGeneral(() -> clearIntrusion(intrusion), 2000L);
        }
    }

    private static void removeIntruderCurse(Intrusion intrusion)
    {
        L2PcInstance player = intrusion.player;
        L2Effect[] effects = player.getAllEffects();
        if (effects != null)
            for (L2Effect effect : effects)
                if (effect.getSkill().getId() == INTRUDER_CURSE && effect.getEffector() == intrusion.executioner)
                    effect.exit();
        if (intrusion.manualParalysis)
        {
            intrusion.manualParalysis = false;
            if (player.getFirstEffect(L2Effect.EffectType.PARALYZE) == null && player.getFirstEffect(L2Effect.EffectType.PETRIFICATION) == null)
                player.stopParalyze(false);
        }
        if (intrusion.manualPetrification)
        {
            intrusion.manualPetrification = false;
            if (player.getFirstEffect(L2Effect.EffectType.PETRIFICATION) == null)
                player.stopAbnormalEffect(L2Character.ABNORMAL_EFFECT_HOLD_2);
        }
    }

    private synchronized void clearIntrusion(Intrusion intrusion)
    {
        if (!intrusions.remove(intrusion.player.getObjectId(), intrusion))
            return;
        removeIntruderCurse(intrusion);
        if (intrusion.executioner.isVisible())
            intrusion.executioner.deleteMe();
    }

    private List<Participant> living()
    {
        List<Participant> result = new ArrayList<>();
        for (Participant entry : participants.values())
            if (entry.alive && eligible(entry.player) && inside(entry.player))
                result.add(entry);
        return result;
    }

    private void eliminate(Participant entry)
    {
        entry.diedInArena = entry.player.isDead() && inside(entry.player);
        entry.alive = false;
        if (entry.player.getEvent() == this)
        {
            removePlayer(entry.player);
            if (entry.diedInArena && online(entry.player))
            {
                entry.player.broadcastPacket(new Die(entry.player));
                entry.player.sendMessage("You may return to town or wait for resurrection when the event ends.");
            }
        }
    }

    private void beginRecovery(List<Participant> living, long now)
    {
        phase = Phase.COUNTDOWN;
        deadline = now + WAVE_RECOVERY;
        for (Participant entry : living)
        {
            entry.recovering = true;
            entry.player.addStatFunc(new FuncMul(Stats.REGENERATE_HP_RATE, 0xFF, this, new LambdaConst(5)));
            entry.player.addStatFunc(new FuncMul(Stats.REGENERATE_MP_RATE, 0xFF, this, new LambdaConst(5)));
        }
        announce("Wave " + wave + " cleared. You have 30 seconds to recover with increased HP and MP regeneration.");
    }

    private void endRecovery(Participant entry)
    {
        if (entry.recovering)
        {
            entry.player.removeStatsOwner(this);
            entry.recovering = false;
        }
    }

    private static int waveBuffAmount(int wave, int maximum)
    {
        return 1 + (int) Math.round((maximum - 1) * waveGrowth(wave, 14.0));
    }

    private void grantWaveSupport(Participant entry)
    {
        L2PcInstance player = entry.player;
        List<L2Skill> buffs = new ArrayList<>(waveSupportBuffs);
        var offhand = player.getSecondaryWeaponItem();
        if (offhand == null || offhand.getItemType() != L2ArmorType.SHIELD)
            buffs.removeIf(skill -> skill.getId() == 4353);
        Collections.shuffle(buffs);
        int buffCount = waveBuffAmount(wave, MAX_WAVE_BUFF_COUNT);
        for (L2Skill maxSkill : buffs.subList(0, Math.min(buffCount, buffs.size())))
        {
            L2Skill skill = SkillTable.getInstance().getInfo(maxSkill.getId(), waveBuffAmount(wave, maxSkill.getLevel()));
            if (skill == null)
                continue;
            L2Effect[] effects = skill.getEffects(player, player, false);
            if (effects.length == 0)
                continue;
            Collections.addAll(entry.supportEffects, effects);
            player.broadcastPacket(new MagicSkillUse(player, player, skill.getDisplayId(), skill.getLevel(), 0, 0));
            player.broadcastPacket(new MagicSkillLaunched(player, skill.getDisplayId(), skill.getLevel()));
        }

        if (Rnd.get(100) >= WAVE_CUBIC_CHANCE)
            return;

        List<L2SkillSummon> cubics = new ArrayList<>();
        for (L2HelperBuff helper : HelperBuffTable.getInstance().getHelperBuffTable())
        {
            if (helper.isMagicClassBuff() != player.isMageClass())
                continue;
            L2Skill skill = SkillTable.getInstance().getInfo(helper.getSkillID(), helper.getSkillLevel());
            if (skill instanceof L2SkillSummon cubic && cubic.isCubic())
                cubics.add(cubic);
        }
        if (cubics.isEmpty())
            return;

        L2SkillSummon cubic = cubics.get(Rnd.get(cubics.size()));
        int slots = 1 + Math.max(0, player.getSkillLevel(L2SkillSummon.SKILL_CUBIC_MASTERY));
        if (player.getCubics().size() >= slots || player.getCubics().stream().anyMatch(active -> active.getId() == cubic.getNpcId()))
            return;

        player.addCubic(cubic, 0, true);
        entry.supportCubic = player.getCubics().stream().filter(active -> active.getId() == cubic.getNpcId()).findFirst().orElse(null);
        player.broadcastUserInfo();
    }

    private void removeWaveSupport(Participant entry)
    {
        L2PcInstance player = entry.player;
        for (L2Effect effect : player.getAllEffects())
            if (entry.supportEffects.contains(effect))
                effect.exit();
        entry.supportEffects.clear();
        if (entry.supportCubic != null && player.getCubics().remove(entry.supportCubic))
        {
            entry.supportCubic.stopAction();
            entry.supportCubic.cancelDisappear();
            player.broadcastUserInfo();
        }
        entry.supportCubic = null;
    }

    private SpawnPlan planSpawns(List<Participant> living)
    {
        Collections.shuffle(living);
        List<List<Location>> hidden = findSpawnGroups(living, false);
        if (!hidden.isEmpty())
            return new SpawnPlan(hidden, false);

        return new SpawnPlan(findSpawnGroups(living, true), true);
    }

    private List<List<Location>> findSpawnGroups(List<Participant> living, boolean visibleSpawn)
    {
        List<List<Location>> spawnGroups = new ArrayList<>();
        for (Participant entry : living)
        {
            List<Location> points = findSpawnPoints(entry.player, living, visibleSpawn);
            if (!points.isEmpty())
                spawnGroups.add(points);
        }
        return spawnGroups;
    }

    private static double waveGrowth(double wave, double divisor)
    {
        double completed = Math.max(0, Math.min(FINAL_WAVE - 1, wave - 1));
        return Math.expm1(-completed / divisor) / Math.expm1(-(FINAL_WAVE - 1) / divisor);
    }

    private static double combatWaveGrowth(int wave, double divisor)
    {
        double scaledWave = 1 + (wave - 1) * (DIFFICULTY_CAP_WAVE - 1.0) / (FINAL_WAVE - 1);
        return waveGrowth(scaledWave, divisor);
    }

    private static double difficultyForWave(int wave)
    {
        return 1 + 2 * combatWaveGrowth(wave, 14.0);
    }

    private static double nightTimeOfDay(int wave, int waveSize, int remaining)
    {
        if (wave == 0 || waveSize <= 0)
            return 0;
        double progress = Math.max(0, Math.min(1, 1 - (double) remaining / waveSize));
        return 6.0 * Math.min(1, (wave - 1 + progress) / FINAL_WAVE);
    }

    private static int medianLevel(int[] levels)
    {
        if (levels.length == 0)
            return 0;
        java.util.Arrays.sort(levels);
        return (levels[(levels.length - 1) / 2] + levels[levels.length / 2]) / 2;
    }

    private int participantMedianLevel()
    {
        return medianLevel(participants.values().stream().mapToInt(entry -> entry.player.getLevel()).toArray());
    }

    private static int waveLevelFor(int median, double difficulty)
    {
        int offset = (int) Math.round(MEDIAN_LEVEL_OFFSET * (Math.max(1, Math.min(3, difficulty)) - 2));
        return Math.max(1, Math.min(Byte.MAX_VALUE, median + offset));
    }

    private static int waveLevelSpread(int median, int level)
    {
        int minimum = Math.max(1, median - MEDIAN_LEVEL_OFFSET);
        int maximum = Math.min(Byte.MAX_VALUE, median + MEDIAN_LEVEL_OFFSET);
        return Math.min(3, Math.min(level - minimum, maximum - level));
    }

    private int targetWaveSize(double difficulty)
    {
        return (int) Math.round(openingWaveSize * difficulty);
    }

    private int activeLimit(double difficulty)
    {
        return Math.min(MAX_MONSTERS, (int) Math.round(openingActiveLimit * difficulty));
    }

    private int pendingBatchSize(double difficulty)
    {
        int limit = activeLimit(difficulty);
        return Math.max(0, Math.min(waveSize - waveSpawned, Math.min(limit - monsters.size(), (limit + 1) / 2)));
    }

    private void initializeOpeningDifficulty(int playerCount)
    {
        double partyDifficulty = 1 + 0.5 * (playerCount - 1);
        festivalOpeningLoad = partyDifficulty * FESTIVAL_OPENING_COUNT / Math.max(1, Config.ALT_FESTIVAL_MIN_PLAYER);
        openingWaveSize = playerCount * OPENING_MOBS_PER_PLAYER;
        openingActiveLimit = Math.min(MAX_MONSTERS, Math.min(openingWaveSize, Math.max(1, (int) Math.ceil(festivalOpeningLoad * 1.25))));
    }

    private void spawnWave()
    {
        List<Participant> living = living();
        if (living.isEmpty())
            return;

        SpawnPlan plan = planSpawns(living);
        if (plan.groups().isEmpty())
        {
            phase = Phase.COUNTDOWN;
            deadline = System.currentTimeMillis() + NOW_DELAY;
            announce("Move to open ground so the next wave can reach you.");
            return;
        }

        for (Participant entry : living)
            endRecovery(entry);
        if (wave == 0)
            initializeOpeningDifficulty(living.size());

        wave++;
        double difficulty = difficultyForWave(wave);
        waveLevel = waveLevelFor(originalMedianLevel, difficulty);
        waveSize = targetWaveSize(difficulty);
        waveSpawned = 0;
        pendingRoles.clear();
        for (Participant entry : living)
        {
            entry.waveStartDamage = entry.damage;
            grantWaveSupport(entry);
        }
        phase = Phase.WAVE;
        spawnBatch(living, plan, difficulty);
        announce("Wave " + wave + " has begun with " + waveSize + " undead (level " + waveLevel + "), arriving in groups.");
    }

    private void completeWave(L2PcInstance admin)
    {
        if (phase != Phase.WAVE)
        {
            admin.sendMessage("There is no active wave to complete.");
            return;
        }
        List<Participant> survivors = living();
        if (survivors.isEmpty())
        {
            admin.sendMessage("There are no survivors to receive the wave score.");
            return;
        }

        int defeatedBefore = defeatedUndead;
        int pending = waveSize - waveSpawned;
        double share = creditWaveCompletion(survivors);
        announce("Wave " + wave + " completed by " + admin.getName() + ". " + (defeatedUndead - defeatedBefore - pending) + " active undead defeated, " + pending
            + " pending undead cleared, and " + (long) share + " points credited to each of " + survivors.size() + " survivors.");
        tick();
    }

    private double creditWaveCompletion(List<Participant> survivors)
    {
        // Include damage already dealt by survivors during this wave while preserving earlier scores.
        double wavePoints = survivors.stream().mapToDouble(entry -> entry.damage - entry.waveStartDamage).sum();
        int killed = 0;
        for (WaveMonster mob : monsters)
        {
            if (mob.isDead())
                continue;
            double remainingHp = mob.getCurrentHp();
            mob.clearAggroList();
            mob.abortAttack();
            mob.abortCast();
            if (mob.doDie(mob))
            {
                wavePoints += remainingHp;
                killed++;
            }
        }

        // Score the pending undead using the same level, variant and festival scaling as a spawned batch.
        int pending = waveSize - waveSpawned;
        double difficulty = difficultyForWave(wave);
        double strength = festivalOpeningLoad * difficulty / activeLimit(difficulty);
        int spread = waveLevelSpread(originalMedianLevel, waveLevel);
        FestivalProfile profile = festivalProfile(originalMedianLevel);
        for (int i = 0; i < pending; i++)
        {
            int level = waveLevel + (spread == 0 ? 0 : Rnd.get(-spread, spread));
            WaveTemplate template = monsterTemplate(nextModel(), level, randomVariant(), profile, strength);
            wavePoints += (int) template.npc().baseHpMax;
        }

        double share = wavePoints / survivors.size();
        for (Participant entry : survivors)
            entry.damage = entry.waveStartDamage + share;
        defeatedUndead += killed + pending;
        waveSpawned = waveSize;
        pendingRoles.clear();
        return share;
    }

    private void winEvent(L2PcInstance admin)
    {
        if (phase != Phase.OPT_OUT && phase != Phase.COUNTDOWN && phase != Phase.WAVE)
        {
            admin.sendMessage("There is no active survival event to win.");
            return;
        }
        updateParticipants();
        List<Participant> survivors = living();
        if (survivors.isEmpty())
        {
            admin.sendMessage("There are no survivors to receive the victory.");
            return;
        }
        if (wave == 0)
        {
            if (originalMedianLevel == 0)
                originalMedianLevel = participantMedianLevel();
            initializeOpeningDifficulty(survivors.size());
        }
        if (phase == Phase.WAVE)
        {
            creditWaveCompletion(survivors);
            completedWaves = wave;
        }
        while (wave < FINAL_WAVE)
        {
            wave++;
            double difficulty = difficultyForWave(wave);
            waveLevel = waveLevelFor(originalMedianLevel, difficulty);
            waveSize = targetWaveSize(difficulty);
            waveSpawned = 0;
            pendingRoles.clear();
            templates.clear();
            for (Participant entry : survivors)
                entry.waveStartDamage = entry.damage;
            creditWaveCompletion(survivors);
            completedWaves = wave;
        }
        announce("All remaining waves completed by " + admin.getName() + ". Victory points credited to " + survivors.size() + " survivors.");
        finish(true, true);
    }

    private void spawnPendingMonsters(List<Participant> living, long now)
    {
        if (now < nextSpawnTime || waveSpawned >= waveSize)
            return;

        double difficulty = difficultyForWave(wave);
        if (pendingBatchSize(difficulty) == 0)
            return;

        SpawnPlan plan = planSpawns(living);
        if (plan.groups().isEmpty())
        {
            nextSpawnTime = System.currentTimeMillis() + NOW_DELAY;
            return;
        }

        spawnBatch(living, plan, difficulty);
    }

    private void spawnBatch(List<Participant> living, SpawnPlan plan, double difficulty)
    {
        int activeLimit = activeLimit(difficulty);
        int count = pendingBatchSize(difficulty);
        if (count <= 0)
            return;

        int levelSpread = waveLevelSpread(originalMedianLevel, waveLevel);
        double strength = festivalOpeningLoad * difficulty / activeLimit;
        FestivalProfile profile = festivalProfile(originalMedianLevel);
        templates.clear();

        List<List<Location>> spawnGroups = plan.groups();
        int spawned = 0, resurrected = 0;
        int melee = 0, archers = 0, mages = 0;
        for (int i = 0; i < count; i++)
        {
            List<Location> points = spawnGroups.get(i % spawnGroups.size());
            Location point = points.get((i / spawnGroups.size()) % points.size());
            boolean visible = visibleToAny(point, living);
            if (tooCloseToAny(point, living) || (visible && !plan.visibleFallback())
                || living.stream().noneMatch(entry -> inKnownRange(point, entry.player)))
                continue;

            int level = waveLevel + (levelSpread == 0 ? 0 : Rnd.get(-levelSpread, levelSpread));
            MonsterModel model = nextModel();
            switch (model.role())
            {
                case MELEE: melee++; break;
                case ARCHER: archers++; break;
                case MAGE: mages++; break;
            }
            Variant variant = randomVariant();
            WaveMonster mob = new WaveMonster(monsterTemplate(model, level, variant, profile, strength), variant);
            mob.setCurrentHpMp(mob.getMaxHp(), mob.getMaxMp());
            mob.setRunning();
            monsters.add(mob);
            mob.spawnMe(point.getX(), point.getY(), point.getZ());
            for (Participant entry : living)
            {
                if (inKnownRange(point, entry.player))
                {
                    entry.player.getKnownList().addKnownObject(mob);
                    mob.getKnownList().addKnownObject(entry.player);
                }
            }
            mob.lastContact = System.currentTimeMillis();
            if (visible)
            {
                mob.actionResumeTime = System.currentTimeMillis() + RESURRECTION_SPAWN_TIME;
                playResurrectionEffect(mob, RESURRECTION_SPAWN_TIME);
                resurrected++;
            }
            else
                mob.pursue(living);
            spawned++;
        }

        waveSpawned += spawned;
        nextSpawnTime = System.currentTimeMillis() + (spawned == 0 ? NOW_DELAY : SPAWN_INTERVAL);
        LOG.info("Ruins of Despair: wave " + wave + " spawned " + spawned + " undead (" + (spawned - resurrected) + " out of view, "
            + resurrected + " resurrected in view), " + waveSpawned + "/" + waveSize
            + " launched, " + monsters.size() + "/" + activeLimit + " active, " + melee + " melee, " + archers + " archers, " + mages + " mages, difficulty " + String.format(java.util.Locale.ROOT, "%.2f", difficulty) + "x.");
    }

    private static boolean tooCloseToAny(Location point, List<Participant> living)
    {
        return living.stream().anyMatch(entry -> Math.hypot(point.getX() - entry.player.getX(), point.getY() - entry.player.getY()) < MIN_SPAWN_DISTANCE);
    }

    private static boolean inKnownRange(Location point, L2PcInstance player)
    {
        int range = player.getKnownList().getDistanceToWatchObject(null);
        double dx = point.getX() - player.getX(), dy = point.getY() - player.getY(), dz = point.getZ() - player.getZ();
        return dx * dx + dy * dy + dz * dz <= (double) range * range
            && player.getWorldRegion() != null
            && player.getWorldRegion().getSurroundingRegions().contains(L2World.getInstance().getRegion(point.getX(), point.getY()));
    }

    private static boolean visibleToAny(Location point, List<Participant> living)
    {
        GeoData geo = GeoData.getInstance();
        for (Participant entry : living)
        {
            L2PcInstance player = entry.player;
            double dx = point.getX() - player.getX(), dy = point.getY() - player.getY();
            double distance = Math.hypot(dx, dy);
            if (distance < MIN_SPAWN_DISTANCE)
                return true;
            if (!inKnownRange(point, player))
                continue;
            double heading = player.getHeading() * Math.PI * 2 / 65536;
            boolean behind = distance >= 1250 && dx * Math.cos(heading) + dy * Math.sin(heading) <= -0.5 * distance;
            if (!behind && geo.canSeeTarget(player.getX(), player.getY(), player.getZ(), point.getX(), point.getY(), point.getZ()))
                return true;
        }
        return false;
    }

    private static boolean reachable(Location point, L2PcInstance player)
    {
        GeoData geo = GeoData.getInstance();
        int x = point.getX(), y = point.getY(), z = point.getZ();
        int tx = player.getX(), ty = player.getY(), tz = player.getZ();
        if (geo.canMove(x, y, z, tx, ty, tz))
            return true;

        List<AbstractNodeLoc> path = PathFinding.getInstance().findPath(x, y, z, tx, ty, tz, false);
        if (path == null || path.size() < 2)
            return false;

        double length = 0;
        for (AbstractNodeLoc step : path)
        {
            length += Math.hypot(step.getX() - x, step.getY() - y);
            if (length > 4500 || !inside(step.getX(), step.getY(), step.getZ(), 0)
                || !geo.canMove(x, y, z, step.getX(), step.getY(), step.getZ()))
                return false;
            x = step.getX();
            y = step.getY();
            z = step.getZ();
        }
        return geo.canMove(x, y, z, tx, ty, tz);
    }

    private void prepareSpawnOptions()
    {
        GeoData geo = GeoData.getInstance();
        long start = System.currentTimeMillis();
        Map<SpawnCell, Location> anchors = new HashMap<>();
        List<Location> candidates = new ArrayList<>();
        for (int gx = -RADIUS_X / SPAWN_GRID_STEP; gx <= RADIUS_X / SPAWN_GRID_STEP; gx++)
        {
            for (int gy = -RADIUS_Y / SPAWN_GRID_STEP; gy <= RADIUS_Y / SPAWN_GRID_STEP; gy++)
            {
                int x = CENTER_X + gx * SPAWN_GRID_STEP, y = CENTER_Y + gy * SPAWN_GRID_STEP;
                if (!geo.hasGeo(x, y))
                    continue;
                int z = geo.getHeight(x, y, CENTER_Z);
                if (!inside(x, y, z, 0))
                    continue;
                Location point = new Location(x, y, z);
                anchors.put(new SpawnCell(gx, gy), point);
                if ((geo.canMove(x, y, z, x + 64, y, z) && geo.canMove(x, y, z, x - 64, y, z))
                    || (geo.canMove(x, y, z, x, y + 64, z) && geo.canMove(x, y, z, x, y - 64, z)))
                    candidates.add(point);
            }
        }

        for (Set<L2Spawn> spawns : SpawnTable.getInstance().getSpawnTable().values())
        {
            for (L2Spawn spawn : spawns)
            {
                if (inside(spawn.getLocX(), spawn.getLocY(), spawn.getLocZ(), 0))
                    candidates.add(new Location(spawn.getLocX(), spawn.getLocY(), spawn.getLocZ()));
            }
        }

        arenaSpawnPoints = List.copyOf(candidates);
        int coveredCount = 0;
        for (Map.Entry<SpawnCell, Location> entry : anchors.entrySet())
        {
            Location anchor = entry.getValue();
            List<Location> covered = new ArrayList<>(), open = new ArrayList<>();
            for (Location point : candidates)
            {
                double distance = Math.hypot(point.getX() - anchor.getX(), point.getY() - anchor.getY());
                if (distance >= MIN_SPAWN_DISTANCE - SPAWN_GRID_STEP && distance <= MAX_SPAWN_DISTANCE + SPAWN_GRID_STEP
                    && Math.abs(point.getZ() - anchor.getZ()) <= 400)
                {
                    if (geo.canSeeTarget(anchor.getX(), anchor.getY(), anchor.getZ(), point.getX(), point.getY(), point.getZ()))
                        open.add(point);
                    else
                        covered.add(point);
                }
            }
            coveredCount += covered.size();
            arenaSpawnOptions.put(entry.getKey(), new SpawnOptions(anchor, List.copyOf(covered), List.copyOf(open)));
        }
        LOG.info("Ruins of Despair: precalculated " + candidates.size() + " spawn points for " + anchors.size() + " arena cells, "
            + coveredCount + " covered positions in " + (System.currentTimeMillis() - start) + " ms.");
    }

    private List<Location> findSpawnPoints(L2PcInstance player, List<Participant> living, boolean visibleSpawn)
    {
        int px = player.getX(), py = player.getY();
        int gx = Math.round((float) (px - CENTER_X) / SPAWN_GRID_STEP);
        int gy = Math.round((float) (py - CENTER_Y) / SPAWN_GRID_STEP);
        SpawnOptions options = arenaSpawnOptions.get(new SpawnCell(gx, gy));
        if (options == null)
        {
            double nearest = Double.MAX_VALUE;
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    SpawnOptions candidate = arenaSpawnOptions.get(new SpawnCell(gx + dx, gy + dy));
                    if (candidate == null)
                        continue;
                    double distance = Math.hypot(candidate.anchor().getX() - px, candidate.anchor().getY() - py);
                    if (distance < nearest)
                    {
                        nearest = distance;
                        options = candidate;
                    }
                }
            }
        }
        List<Location> points = new ArrayList<>();
        if (options != null)
        {
            List<List<Location>> groups = visibleSpawn ? List.of(options.open(), options.covered()) : List.of(options.covered(), options.open());
            for (List<Location> candidates : groups)
            {
                searchSpawnCandidates(candidates, player, living, visibleSpawn, points);
                if (points.size() >= 6)
                    return points;
            }

            if (points.isEmpty())
            {
                // Check the remaining precalculated points if the nearest cell has no suitable route.
                Set<Location> searched = new HashSet<>(options.covered());
                searched.addAll(options.open());
                List<Location> remaining = arenaSpawnPoints.stream().filter(point -> !searched.contains(point)).toList();
                searchSpawnCandidates(remaining, player, living, visibleSpawn, points);
            }
        }
        else
            searchSpawnCandidates(arenaSpawnPoints, player, living, visibleSpawn, points);
        return points;
    }

    private static void searchSpawnCandidates(List<Location> candidates, L2PcInstance player, List<Participant> living,
        boolean visibleSpawn, List<Location> points)
    {
        int px = player.getX(), py = player.getY(), pz = player.getZ();
        int offset = candidates.isEmpty() ? 0 : Rnd.get(candidates.size());
        int probes = 0;
        for (int i = 0; i < candidates.size() && (probes < 24 || points.isEmpty()); i++)
        {
            Location point = candidates.get((offset + i) % candidates.size());
            double distance = Math.hypot(point.getX() - px, point.getY() - py);
            if (distance > MAX_SPAWN_DISTANCE || Math.abs(point.getZ() - pz) > 200
                || !inKnownRange(point, player) || tooCloseToAny(point, living)
                || visibleSpawn != visibleToAny(point, living))
                continue;
            probes++;
            if (reachable(point, player))
            {
                points.add(point);
                if (points.size() >= 6)
                    return;
            }
        }
    }

    private static L2Skill rangedDamageSpell(L2NpcTemplate template)
    {
        if (template.getSkills() == null)
            return null;

        return template.getSkills().values().stream()
            .filter(skill -> skill.isMagic() && !skill.isPassive() && skill.isOffensive()
                && skill.getTargetType() == L2Skill.SkillTargetType.TARGET_ONE
                && skill.getCastRange() >= 300 && skill.getCastRange() <= 600 && skill.getMagicLevel() > 0
                && !skill.hasEffects()
                && (skill.getSkillType() == L2Skill.SkillType.MDAM || skill.getId() == 4002 || skill.getId() == 4152))
            .min(Comparator.comparingInt(L2Skill::getId)).orElse(null);
    }

    private static L2Skill spellForLevel(int skillId, int level)
    {
        SkillTable skills = SkillTable.getInstance();
        L2Skill closest = null;
        for (int rank = 1; rank <= skills.getMaxLevel(skillId); rank++)
        {
            L2Skill skill = skills.getInfo(skillId, rank);
            if (skill != null && skill.getMagicLevel() > 0
                && (closest == null || Math.abs(skill.getMagicLevel() - level) < Math.abs(closest.getMagicLevel() - level)))
                closest = skill;
        }
        if (closest == null)
            throw new IllegalStateException("Could not scale undead spell " + skillId + " to level " + level);
        return closest;
    }

    private void loadMonsterModels()
    {
        Map<Role, Map<String, MonsterModel>> models = new EnumMap<>(Role.class);
        for (Role role : Role.values())
            models.put(role, new TreeMap<>());

        for (int level = 1; level <= Byte.MAX_VALUE; level++)
        {
            List<L2NpcTemplate> melee = new ArrayList<>();
            for (L2NpcTemplate candidate : NpcTable.getInstance().getAllMonstersOfLevel(level))
            {
                if (candidate.isQuestMonster || candidate.baseHpMax <= 0 || candidate.basePAtk <= 0 || candidate.baseRunSpd <= 0
                    || candidate.rewardExp <= 0 || candidate.AI == L2NpcTemplate.AIType.CORPSE)
                    continue;

                if (candidate.isUndead)
                {
                    if (candidate.AI == L2NpcTemplate.AIType.ARCHER)
                        models.get(Role.ARCHER).merge(candidate.jClass, new MonsterModel(candidate, Role.ARCHER, 0),
                            (first, second) -> first.appearance().npcId < second.appearance().npcId ? first : second);
                    else
                    {
                        if (candidate.AI != L2NpcTemplate.AIType.MAGE)
                            models.get(Role.MELEE).merge(candidate.jClass, new MonsterModel(candidate, Role.MELEE, 0),
                                (first, second) -> first.appearance().npcId < second.appearance().npcId ? first : second);

                        L2Skill spell = rangedDamageSpell(candidate);
                        if (spell != null)
                            models.get(Role.MAGE).merge(candidate.jClass, new MonsterModel(candidate, Role.MAGE, spell.getId()),
                                (first, second) -> first.appearance().npcId < second.appearance().npcId ? first : second);
                    }
                }
                if (candidate.baseAtkRange <= 80)
                    melee.add(candidate);
            }

            if (!melee.isEmpty())
            {
                melee.sort(Comparator.comparingDouble(candidate -> candidate.baseHpMax));
                levelStats.put(level, melee.get(melee.size() / 2));
            }
        }

        for (Role role : Role.values())
        {
            List<MonsterModel> pool = new ArrayList<>(models.get(role).values());
            if (pool.isEmpty())
                throw new IllegalStateException("No suitable undead " + role + " models found.");
            modelsByRole.put(role, pool);
        }
        if (levelStats.isEmpty())
            throw new IllegalStateException("No suitable monster statistics found.");
    }

    private MonsterModel nextModel()
    {
        if (pendingRoles.isEmpty())
        {
            Collections.addAll(pendingRoles, Role.MELEE, Role.MELEE, Role.MELEE, Role.ARCHER, Role.MAGE);
            Collections.shuffle(pendingRoles);
        }
        List<MonsterModel> pool = modelsByRole.get(pendingRoles.remove(pendingRoles.size() - 1));
        return pool.get(Rnd.get(pool.size()));
    }

    private void loadFestivalProfiles()
    {
        for (int bracket = 0; bracket < SevenSignsFestival.FESTIVAL_COUNT; bracket++)
        {
            int maxLevel = SevenSignsFestival.getMaxLevelForFestival(bracket);
            L2NpcTemplate normal = statsForLevel(maxLevel);
            double hp = 0, pAtk = 0, pDef = 0, mAtk = 0, mDef = 0, pAtkSpd = 0, mAtkSpd = 0;
            // SevenSignsFestival's Dawn and Dusk primary spawn lists share this sixteen-mob mix.
            for (int i = 0; i < FESTIVAL_SPAWN_WEIGHTS.length; i++)
            {
                L2NpcTemplate festival = NpcTable.getInstance().getTemplate(12622 + bracket * FESTIVAL_SPAWN_WEIGHTS.length + i);
                if (festival == null || !"L2FestivalMonster".equals(festival.type))
                    throw new IllegalStateException("Missing Festival of Darkness combat template for bracket " + bracket);
                int weight = FESTIVAL_SPAWN_WEIGHTS[i];
                hp += festival.baseHpMax * weight;
                pAtk += festival.basePAtk * weight;
                pDef += festival.basePDef * weight;
                mAtk += festival.baseMAtk * weight;
                mDef += festival.baseMDef * weight;
                pAtkSpd += festival.basePAtkSpd * weight;
                mAtkSpd += festival.baseMAtkSpd * weight;
            }
            festivalProfiles.add(new FestivalProfile(hp / FESTIVAL_OPENING_COUNT / normal.baseHpMax,
                pAtk / FESTIVAL_OPENING_COUNT / normal.basePAtk, pDef / FESTIVAL_OPENING_COUNT / normal.basePDef,
                mAtk / FESTIVAL_OPENING_COUNT / normal.baseMAtk, mDef / FESTIVAL_OPENING_COUNT / normal.baseMDef,
                pAtkSpd / FESTIVAL_OPENING_COUNT / normal.basePAtkSpd, mAtkSpd / FESTIVAL_OPENING_COUNT / normal.baseMAtkSpd));
        }
    }

    private FestivalProfile festivalProfile(int level)
    {
        for (int bracket = 0; bracket < festivalProfiles.size() - 1; bracket++)
            if (level <= SevenSignsFestival.getMaxLevelForFestival(bracket))
                return festivalProfiles.get(bracket);
        return festivalProfiles.get(festivalProfiles.size() - 1);
    }

    private int chanceForWave(int initial, int maximum)
    {
        return (int) Math.round(initial + (maximum - initial) * waveGrowth(wave, 7.0));
    }

    private double supplyDropChance()
    {
        return 0.5 * chanceForWave(100, 200) / (100.0 * openingWaveSize);
    }

    private static int variantChance(int wave)
    {
        return 1 + (int) Math.round(14 * combatWaveGrowth(wave, 7.0));
    }

    private Variant randomVariant()
    {
        if (Rnd.get(100) >= variantChance(wave))
            return Variant.NORMAL;
        return Rnd.get(2) == 0 ? Variant.SWIFT : Variant.TANK;
    }

    private L2NpcTemplate statsForLevel(int level)
    {
        L2NpcTemplate stats = levelStats.get(level);
        for (int offset = 1; stats == null && offset <= Byte.MAX_VALUE; offset++)
        {
            stats = levelStats.get(level - offset);
            if (stats == null)
                stats = levelStats.get(level + offset);
        }
        return stats;
    }

    private WaveTemplate monsterTemplate(MonsterModel model, int level, Variant variant, FestivalProfile profile, double strength)
    {
        TemplateKey key = new TemplateKey(model, level, variant);
        WaveTemplate cached = templates.get(key);
        if (cached != null)
            return cached;

        L2NpcTemplate appearance = model.appearance();
        L2NpcTemplate stats = statsForLevel(level);
        StatsSet set = template(appearance, stats, level, appearance.name, "Lv. " + level, "L2Monster");

        // Retain the model's native base speeds so the speed modifiers also scale its animations.
        double movementScale = variant == Variant.SWIFT ? 1.4 : 1;
        int runSpeed = (int) Math.round(Math.max(135, stats.baseRunSpd) * movementScale);
        int walkSpeed = (int) Math.round(stats.baseWalkSpd * movementScale);
        set.set("baseRunSpd", Math.max(1, appearance.baseRunSpd));
        set.set("baseWalkSpd", Math.max(1, appearance.baseWalkSpd));
        set.set("baseAtkRange", model.role() == Role.ARCHER ? appearance.baseAtkRange : 40);
        set.set("AI", model.role() == Role.ARCHER ? "ARCHER" : model.role() == Role.MAGE ? "MAGE" : "FIGHTER");

        double chance = variantChance(wave) / 100.0;
        double hpScale = profile.hp() * strength / (1 + chance * 0.4);
        double attackScale = strength / (1 + chance * 0.1);
        double defenseScale = variant == Variant.TANK ? 1.3 : 1;
        set.set("baseHpMax", Math.max(1, stats.baseHpMax * hpScale * (variant == Variant.TANK ? 1.8 : 1)));
        set.set("basePAtk", Math.max(1, (int) Math.round(stats.basePAtk * profile.pAtk() * attackScale)));
        set.set("baseMAtk", Math.max(1, (int) Math.round(stats.baseMAtk * profile.mAtk() * attackScale)));
        set.set("basePDef", Math.max(1, (int) Math.round(stats.basePDef * profile.pDef() * defenseScale)));
        set.set("baseMDef", Math.max(1, (int) Math.round(stats.baseMDef * profile.mDef() * defenseScale)));
        int attackSpeed = Math.max(1, (int) Math.round(stats.basePAtkSpd * profile.pAtkSpd() * (variant == Variant.SWIFT ? 1.2 : 1)));
        set.set("basePAtkSpd", Math.max(1, appearance.basePAtkSpd));
        set.set("baseMAtkSpd", Math.max(1, (int) Math.round(stats.baseMAtkSpd * profile.mAtkSpd())));

        set.set("isUndead", 1);
        L2NpcTemplate result = new L2NpcTemplate(set);
        result.setRace(appearance.race);
        if (model.role() == Role.MAGE)
            result.addSkill(spellForLevel(model.spellId(), level));
        WaveTemplate waveTemplate = new WaveTemplate(result, runSpeed, walkSpeed, attackSpeed);
        templates.put(key, waveTemplate);
        return waveTemplate;
    }

    private static StatsSet template(L2NpcTemplate appearance, L2NpcTemplate stats, int level, String name, String title, String type)
    {
        StatsSet set = new StatsSet();
        set.set("npcId", appearance.npcId);
        set.set("idTemplate", appearance.idTemplate);
        set.set("name", name);
        set.set("title", title);
        set.set("serverSideName", true);
        set.set("serverSideTitle", true);
        set.set("sex", appearance.sex);
        set.set("type", type);
        set.set("jClass", appearance.jClass);
        set.set("level", level);
        set.set("collisionRadius", appearance.collisionRadius);
        set.set("collisionHeight", appearance.collisionHeight);
        set.set("baseSTR", stats.baseSTR);
        set.set("baseCON", stats.baseCON);
        set.set("baseDEX", stats.baseDEX);
        set.set("baseINT", stats.baseINT);
        set.set("baseWIT", stats.baseWIT);
        set.set("baseMEN", stats.baseMEN);
        set.set("baseHpMax", stats.baseHpMax);
        set.set("baseCpMax", 0);
        set.set("baseMpMax", stats.baseMpMax);
        set.set("baseHpReg", stats.baseHpReg);
        set.set("baseMpReg", stats.baseMpReg);
        set.set("basePAtk", stats.basePAtk);
        set.set("basePDef", stats.basePDef);
        set.set("baseMAtk", stats.baseMAtk);
        set.set("baseMDef", stats.baseMDef);
        set.set("basePAtkSpd", stats.basePAtkSpd);
        set.set("baseMAtkSpd", stats.baseMAtkSpd);
        set.set("baseAtkRange", 40);
        set.set("baseCritRate", stats.baseCritRate);
        set.set("baseWalkSpd", appearance.baseWalkSpd);
        set.set("baseRunSpd", appearance.baseRunSpd);
        set.set("rewardExp", 0);
        set.set("rewardSp", 0);
        set.set("aggroRange", 0);
        set.set("factionRange", 0);
        set.set("absorbType", "LAST_HIT");
        set.set("rhand", appearance.rhand);
        set.set("lhand", appearance.lhand);
        set.set("armor", appearance.armor);
        set.set("AI", "FIGHTER");
        return set;
    }

    private class WaveMonster extends L2MonsterInstance
    {
        private L2Character preferred;
        private L2PcInstance killer;
        private long lastContact;
        private long actionResumeTime;
        private TeleportDestination pendingTeleport;
        private long teleportAt;
        private boolean deleted;

        WaveMonster(WaveTemplate waveTemplate, Variant variant)
        {
            super(IdFactory.getInstance().getNextId(), waveTemplate.npc());
            L2NpcTemplate template = waveTemplate.npc();
            double runMultiplier = (double) waveTemplate.runSpeed() / template.baseRunSpd;
            double walkMultiplier = (double) waveTemplate.walkSpeed() / template.baseWalkSpd;
            addStatFunc(new FuncMul(Stats.RUN_SPEED, 0x10, this, new Lambda()
            {
                @Override
                public double calc(Env env)
                {
                    return env.character.isRunning() ? runMultiplier : walkMultiplier;
                }
            }));
            addStatFunc(new FuncMul(Stats.POWER_ATTACK_SPEED, 0x10, this,
                new LambdaConst((double) waveTemplate.attackSpeed() / template.basePAtkSpd)));
            setMustRewardExpSp(false);
            if (variant == Variant.TANK)
            {
                // Match Lisvus EffectGrow and the native client's body enlargement.
                setCollisionRadius(getCollisionRadius() * 1.19);
                startAbnormalEffect(L2Character.ABNORMAL_EFFECT_GROW);
            }
        }

        @Override
        public void reduceCurrentHp(double damage, L2Character attacker, boolean awake, boolean isDot)
        {
            synchronized (RuinsOfDespair.this)
            {
                if (phase != Phase.WAVE || attacker == null)
                    return;
                L2PcInstance player = attacker.getActingPlayer();
                Participant entry = player == null ? null : participants.get(player.getObjectId());
                if (entry == null || !entry.alive || player.isDead() || player.getEvent() != RuinsOfDespair.this || !inside(player))
                    return;

                double before = getCurrentHp();
                preferred = attacker == player.getPet() && availableSummon(player.getPet()) ? attacker : player;
                super.reduceCurrentHp(damage, attacker, awake, isDot);
                entry.damage += Math.max(0, before - getCurrentHp());
            }
        }

        @Override
        public void onDamageGiven(L2Character target, int damage, boolean mcrit, boolean pcrit, boolean miss)
        {
            synchronized (RuinsOfDespair.this)
            {
                L2PcInstance owner = target == null ? null : target.getActingPlayer();
                Participant entry = owner == null ? null : participants.get(owner.getObjectId());
                if (phase == Phase.WAVE && !isDead() && entry != null && entry.alive
                    && owner.getEvent() == RuinsOfDespair.this && inside(target)
                    && (target == owner || target == owner.getPet()))
                    lastContact = System.currentTimeMillis();
            }
        }

        @Override
        public boolean doDie(L2Character attacker)
        {
            synchronized (RuinsOfDespair.this)
            {
                if (!super.doDie(attacker))
                    return false;
                killer = attacker == null ? null : attacker.getActingPlayer();
                if (phase == Phase.WAVE && killer != null && participants.containsKey(killer.getObjectId()))
                {
                    defeatedUndead++;
                    Participant entry = participants.get(killer.getObjectId());
                    if (entry.alive && !killer.isDead() && killer.getEvent() == RuinsOfDespair.this && inside(killer))
                    {
                        double restore = isOverhit() && getOverhitAttacker() == attacker && getOverhitDamage() > 0
                            ? OVERHIT_MP_RESTORE : KILL_MP_RESTORE;
                        killer.setCurrentMp(killer.getCurrentMp() + killer.getMaxMp() * restore);
                    }
                }
                corpses.add(this);
                return true;
            }
        }

        @Override
        public int getDecayTime()
        {
            return CORPSE_DECAY_TIME;
        }

        @Override
        public void onDecay()
        {
            synchronized (RuinsOfDespair.this)
            {
                if (!deleted)
                {
                    setDecayed(true);
                    deleteMe();
                }
            }
        }

        @Override
        public void deleteMe()
        {
            synchronized (RuinsOfDespair.this)
            {
                if (deleted)
                    return;
                deleted = true;
                setDecayed(true);
                DecayTaskManager.getInstance().cancelDecayTask(this);
                corpses.remove(this);
                super.deleteMe();
            }
        }

        private boolean availableSummon(L2Summon summon)
        {
            return summon != null && !summon.isDead() && summon.isVisible() && inside(summon);
        }

        private boolean availableTarget(L2Character target, List<Participant> living)
        {
            if (target == null || target.isDead() || !inside(target))
                return false;
            L2PcInstance owner = target.getActingPlayer();
            return living.stream().anyMatch(entry -> entry.player == owner
                && (target == owner || target == owner.getPet() && availableSummon(owner.getPet())));
        }

        private L2Character nearestTarget(List<Participant> living)
        {
            L2Character nearest = null;
            double nearestDistance = Double.MAX_VALUE;
            for (Participant entry : living)
            {
                L2PcInstance player = entry.player;
                double playerDistance = Math.hypot(player.getX() - getX(), player.getY() - getY());
                if (playerDistance < nearestDistance)
                {
                    nearest = player;
                    nearestDistance = playerDistance;
                }
                L2Summon summon = player.getPet();
                if (availableSummon(summon))
                {
                    double summonDistance = Math.hypot(summon.getX() - getX(), summon.getY() - getY());
                    if (summonDistance < nearestDistance)
                    {
                        nearest = summon;
                        nearestDistance = summonDistance;
                    }
                }
            }
            return nearest;
        }

        private double collisionRadius(L2Character character)
        {
            if (character instanceof L2PcInstance player)
                return player.getCollisionRadius();
            if (character instanceof L2NpcInstance npc)
                return npc.getCollisionRadius();
            return character.getTemplate().collisionRadius;
        }

        private Location findTeleportPoint(L2Character target)
        {
            GeoData geo = GeoData.getInstance();
            int tx = target.getX(), ty = target.getY(), tz = target.getZ();
            int baseRadius = Math.max(80, (int) Math.ceil(getCollisionRadius() + collisionRadius(target) + 32));
            double start = Rnd.get() * Math.PI * 2;
            List<L2Object> nearby = L2World.getInstance().getVisibleObjects(target, baseRadius + 256);
            for (int radius : new int[] {baseRadius, baseRadius + 64, baseRadius + 128})
            {
                for (int i = 0; i < 12; i++)
                {
                    double angle = start + i * Math.PI / 6;
                    int x = tx + (int) Math.round(Math.cos(angle) * radius);
                    int y = ty + (int) Math.round(Math.sin(angle) * radius);
                    if (!geo.hasGeo(x, y))
                        continue;
                    int z = geo.getHeight(x, y, tz);
                    if (Math.abs(z - tz) > 128 || !inside(x, y, z, 0) || !geo.canMove(x, y, z, tx, ty, tz))
                        continue;
                    boolean occupied = nearby.stream().anyMatch(object -> object instanceof L2Character character
                        && character != this && !character.isDead() && Math.abs(character.getZ() - z) < 80
                        && Math.hypot(character.getX() - x, character.getY() - y) < getCollisionRadius() + collisionRadius(character) + 16);
                    if (!occupied)
                        return new Location(x, y, z);
                }
            }
            return null;
        }

        private TeleportDestination randomTeleportDestination(List<Participant> living)
        {
            List<L2Character> targets = new ArrayList<>();
            for (Participant entry : living)
            {
                targets.add(entry.player);
                L2Summon summon = entry.player.getPet();
                if (availableSummon(summon))
                    targets.add(summon);
            }
            Collections.shuffle(targets);
            for (L2Character target : targets)
            {
                if (!availableTarget(target, living))
                    continue;
                Location point = findTeleportPoint(target);
                if (point != null)
                    return new TeleportDestination(target, point);
            }
            return null;
        }

        private void completeTeleport(List<Participant> living, long now)
        {
            L2Character target = pendingTeleport.target();
            pendingTeleport = null;
            if (isMovementDisabled() || now - lastContact < CONTACT_TIMEOUT)
                return;
            Location point = availableTarget(target, living) ? findTeleportPoint(target) : null;
            if (point == null)
            {
                TeleportDestination alternative = randomTeleportDestination(living);
                if (alternative == null)
                    return;
                target = alternative.target();
                point = alternative.point();
            }
            preferred = target;
            clearAggroList();
            teleToLocation(point, false);
            lastContact = now;
            actionResumeTime = now + TELEPORT_CAST_TIME + 500;
            playTeleportEffect(this);
            LOG.info("Ruins of Despair: " + getName() + " teleported beside " + target.getName() + " after 30 seconds without contact.");
        }

        void pursue(List<Participant> living)
        {
            long now = System.currentTimeMillis();
            if (isDead() || now < actionResumeTime)
                return;

            if (pendingTeleport != null)
            {
                if (now >= teleportAt)
                    completeTeleport(living, now);
                return;
            }

            L2Character target = preferred;
            if (!availableTarget(target, living))
            {
                preferred = null;
                target = nearestTarget(living);
            }
            if (target == null)
                return;
            if (now - lastContact >= CONTACT_TIMEOUT && !isMovementDisabled() && !isCastingNow())
            {
                pendingTeleport = randomTeleportDestination(living);
                if (pendingTeleport != null)
                {
                    getAI().setIntention(CtrlIntention.AI_INTENTION_IDLE);
                    stopMove(null);
                    abortAttack();
                    teleportAt = now + TELEPORT_CAST_TIME;
                    playTeleportEffect(this);
                    return;
                }
            }

            setRunning();
            if (getKnownList().knowsObject(target))
            {
                if (getAI().getAttackTarget() != target || getAI().getIntention() != CtrlIntention.AI_INTENTION_ATTACK)
                {
                    clearAggroList();
                    addDamageHate(target, 0, 1);
                    getAI().setIntention(CtrlIntention.AI_INTENTION_ATTACK, target);
                }
            }
            else
                getAI().setIntention(CtrlIntention.AI_INTENTION_MOVE_TO, new Location(target.getX(), target.getY(), target.getZ()));
        }
    }

    private void dropSupplies(WaveMonster mob)
    {
        L2PcInstance player = mob.killer;
        if (player == null || !participants.containsKey(player.getObjectId()))
            return;

        int item = POTIONS[Rnd.get(POTIONS.length)];
        int count = 3;
        mob.dropItem(player, item, count);
        LOG.info("Ruins of Despair: " + mob.getName() + " dropped supplies (" + item + " x" + count + ").");
    }

    private void restoreSpawns()
    {
        int restoredCount = 0;
        for (L2Spawn spawn : suspendedSpawns)
        {
            // Keep the old spawn disabled so an already queued respawn cannot duplicate it.
            try
            {
                L2Spawn restored = new L2Spawn(spawn.getTemplate());
                restored.setAmount(spawn.getAmount());
                restored.setId(spawn.getId());
                restored.setLocX(spawn.getLocX());
                restored.setLocY(spawn.getLocY());
                restored.setLocZ(spawn.getLocZ());
                restored.setLocation(spawn.getLocation());
                restored.setHeading(spawn.getHeading());
                restored.setRespawnDelay(spawn.getRespawnDelay());
                restored.setRespawnMinDelay(spawn.getRespawnMinDelay());
                restored.setRespawnMaxDelay(spawn.getRespawnMaxDelay());
                restored.setCustom(spawn.isCustom());

                Set<L2Spawn> entries = SpawnTable.getInstance().getSpawns(spawn.getNpcId());
                if (entries.remove(spawn))
                {
                    entries.add(restored);
                    restored.init();
                    restoredCount++;
                }
            }
            catch (Exception e)
            {
                LOG.log(Level.SEVERE, "Could not restore NPC spawn " + spawn.getId(), e);
                spawn.init();
            }
        }
        if (restoredCount > 0)
            LOG.info("Ruins of Despair: restored " + restoredCount + " original spawn records.");
        suspendedSpawns.clear();
    }

    private synchronized void finish(boolean award)
    {
        finish(award, false);
    }

    private void finish(boolean award, boolean sunrise)
    {
        Set<Integer> dawnSurvivors = new HashSet<>();
        if (sunrise)
            for (Participant entry : living())
                dawnSurvivors.add(entry.player.getObjectId());
        Phase previous = phase;
        phase = Phase.IDLE;
        setEventState(EventState.INITIAL);

        for (Intrusion intrusion : new ArrayList<>(intrusions.values()))
            clearIntrusion(intrusion);
        for (WaveMonster mob : monsters)
            mob.deleteMe();
        monsters.clear();
        for (WaveMonster corpse : new ArrayList<>(corpses))
            corpse.deleteMe();

        for (Participant entry : participants.values())
        {
            endRecovery(entry);
            if (entry.player.getEvent() == this)
                removePlayer(entry.player);
        }
        if (previous == Phase.COUNTDOWN || previous == Phase.WAVE)
            resurrectFallenPlayers();
        restoreSpawns();

        if (sunrise)
        {
            for (L2PcInstance viewer : viewers)
                if (browser(viewer))
                    viewer.sendPacket(new PluginEvent("{\"phase\":\"SUNRISE\",\"survived\":" + dawnSurvivors.contains(viewer.getObjectId())
                        + ",\"medianLevel\":" + originalMedianLevel + ",\"totalWaves\":" + FINAL_WAVE + "}"));
            dawnUntil = System.currentTimeMillis() + SUNRISE_PRESENTATION;
        }
        else
            clearViewers();

        for (RewardNpc keeper : rewardNpcs)
            keeper.deleteMe();
        rewardNpcs.clear();
        if (award && completedWaves > 0 && defeatedUndead > 0)
        {
            List<Participant> top = participants.values().stream()
                .filter(entry -> entry.damage > 0)
                .sorted(Comparator.comparingDouble((Participant entry) -> entry.damage).reversed().thenComparingInt(entry -> entry.player.getObjectId()))
                .limit(3).toList();
            StringBuilder result = new StringBuilder();
            int rank = 0;
            for (Participant entry : top)
            {
                rank++;
                RewardAmounts amounts = rewardAmounts(completedWaves, sunrise ? 100 : WIPE_REWARD_PERCENT, entry.damage);
                ArenaReward reward = new ArenaReward(rank, amounts);
                if (islandParticipants.contains(entry.player.getObjectId()))
                    saveIslandClaim(entry.player, amounts, sunrise);
                else if (sunrise)
                    winners.put(entry.player.getObjectId(), reward);
                else
                    pendingWipeRewards.add(new WipeReward(entry.player.getObjectId(), reward, completedWaves, System.currentTimeMillis() + WIPE_REWARD_DURATION));
                result.append(rank).append(". ").append(entry.player.getName()).append(" - ").append((long) entry.damage).append(" damage<br>");
            }
            if (sunrise)
            {
                rankings = result.toString();
                for (int id : dawnSurvivors)
                {
                    if (islandParticipants.contains(id))
                        continue;
                    L2PcInstance player = participants.get(id).player;
                    spawnRewardKeeper(player);
                    player.sendMessage("Survival Keeper has appeared beside you. Eligible rewards can be claimed for two minutes.");
                }
                if (rewardNpcs.isEmpty() && !winners.isEmpty())
                {
                    RewardNpc keeper = new RewardNpc();
                    rewardNpcs.add(keeper);
                    keeper.spawnMe(ARRIVAL_X, ARRIVAL_Y, GeoData.getInstance().getHeight(ARRIVAL_X, ARRIVAL_Y, CENTER_Z));
                }
                if (!rewardNpcs.isEmpty())
                {
                    phase = Phase.REWARDS;
                    deadline = System.currentTimeMillis() + REWARD_DURATION;
                }
                announce("Sunrise! " + dawnSurvivors.size() + " survivors endured the night through wave " + wave + ", defeating " + defeatedUndead
                    + " undead. " + (rewardNpcs.isEmpty() ? "Talking Island registrants can claim their rewards from the registrar."
                        : "Local reward keepers are available for two minutes; Talking Island registrants can claim from the registrar."));
            }
            else
            {
                payWipeRewards(System.currentTimeMillis());
                announce("The last survivor has fallen on wave " + wave + " after defeating " + defeatedUndead
                    + " undead and clearing " + completedWaves + " waves. The top three damage dealers receive " + WIPE_REWARD_PERCENT + "% of their earned reward.");
            }
        }
        else if (award)
            announce((sunrise ? "Sunrise! " : "The last survivor has fallen. ") + "No waves were cleared, so no rewards were earned.");
        else if (previous != Phase.REWARDS && previous != Phase.IDLE)
            announce("The siege has ended. The ruins have returned to normal.");

        pendingTravel.values().removeIf(travel -> travel.kind() == TravelKind.ENTRY);
        islandParticipants.clear();
        islandRun = false;
        processIslandReturns();
        if (phase == Phase.IDLE)
        {
            participants.clear();
            winners.clear();
            claimed.clear();
        }
        updateBots();
    }

    private void spawnRewardKeeper(L2PcInstance player)
    {
        Location point = nearbySpiritPoint(player);
        RewardNpc keeper = new RewardNpc();
        rewardNpcs.add(keeper);
        keeper.setHeading(net.sf.l2j.gameserver.util.Util.calculateHeadingFrom(point.getX(), point.getY(), player.getX(), player.getY()));
        keeper.spawnMe(point.getX(), point.getY(), point.getZ());
        player.getKnownList().addKnownObject(keeper);
    }

    private void saveIslandClaim(L2PcInstance player, RewardAmounts amounts, boolean sunrise)
    {
        int id = player.getObjectId();
        String key = "c:" + id + ":" + Long.toString(eventStartTime / 1000L, 36);
        String value = amounts.exp() + "," + amounts.sp() + "," + amounts.adena() + "," + sunrise;
        storeIslandData(key, value);
        islandClaims.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new IslandClaim(key, amounts, sunrise));
        if (online(player))
            player.sendMessage("Your Ruins of Despair reward can be claimed from the Talking Island registrar.");
    }

    private void resurrectFallenPlayers()
    {
        for (Participant entry : participants.values())
        {
            if (!entry.diedInArena)
                continue;
            entry.diedInArena = false;
            L2PcInstance player = L2World.getInstance().getPlayer(entry.player.getObjectId());
            if (player == null || !canReviveInArena(player))
                continue;
            playResurrectionEffect(player, RESURRECTION_SPAWN_TIME);
            ThreadPoolManager.getInstance().scheduleGeneral(() -> {
                if (canReviveInArena(player))
                    player.doRevive();
            }, RESURRECTION_SPAWN_TIME);
        }
    }

    private static boolean canReviveInArena(L2PcInstance player)
    {
        return online(player) && player.isDead() && inside(player) && player.getEvent() == null
            && !player.isTeleporting() && !player.isPendingRevive();
    }

    private static L2NpcTemplate resurrectionTemplate()
    {
        L2NpcTemplate base = NpcTable.getInstance().getTemplate(7656);
        return new L2NpcTemplate(template(base, base, 1, "Resurrection Spirit", "", "L2Npc"));
    }

    private static Location nearbySpiritPoint(L2Character target)
    {
        GeoData geo = GeoData.getInstance();
        int x = target.getX(), y = target.getY(), z = target.getZ();
        for (int[] offset : new int[][] {{96, 0}, {-96, 0}, {0, 96}, {0, -96}})
        {
            int sx = x + offset[0], sy = y + offset[1], sz = geo.getHeight(sx, sy, z);
            if (inside(sx, sy, sz, 0) && geo.canMove(x, y, z, sx, sy, sz))
                return new Location(sx, sy, sz);
        }
        return new Location(x, y, z);
    }

    private static void playResurrectionEffect(L2Character target, int hitTime)
    {
        Location point = nearbySpiritPoint(target);
        L2NpcInstance spirit = new L2NpcInstance(IdFactory.getInstance().getNextId(), resurrectionTemplate())
        {
            @Override
            public void onInteract(L2PcInstance player) {}
        };
        spirit.setIsInvul(true);
        spirit.setIsImmobilized(true);
        spirit.setHeading(net.sf.l2j.gameserver.util.Util.calculateHeadingFrom(point.getX(), point.getY(), target.getX(), target.getY()));
        spirit.spawnMe(point.getX(), point.getY(), point.getZ());
        List<L2PcInstance> observers = new ArrayList<>(target.getKnownList().getKnownPlayers().values());
        if (target instanceof L2PcInstance player)
            observers.add(player);
        MagicSkillUse cast = new MagicSkillUse(spirit, target, RESURRECTION_VISUAL, 1, hitTime, 0);
        MagicSkillLaunched launched = new MagicSkillLaunched(spirit, RESURRECTION_VISUAL, 1, new L2Object[] {target});
        for (L2PcInstance observer : observers)
        {
            if (online(observer) && (observer.getKnownList().knowsObject(spirit) || inKnownRange(point, observer)))
            {
                observer.getKnownList().addKnownObject(spirit);
                observer.sendPacket(cast);
                observer.sendPacket(launched);
            }
        }
        ThreadPoolManager.getInstance().scheduleGeneral(spirit::deleteMe, hitTime + 3000L);
    }

    private static RewardAmounts rewardAmounts(int completedWaves, int percent, double score)
    {
        double earnedScore = Math.max(0, score) * Math.max(0, Math.min(FINAL_WAVE, completedWaves)) * percent / (FINAL_WAVE * 100.0);
        return new RewardAmounts((long) (earnedScore * EXP_SP_PER_POINT * Config.RATE_XP),
            (int) (earnedScore * EXP_SP_PER_POINT * Config.RATE_SP),
            (int) (earnedScore * ADENA_PER_POINT * Config.RATE_DROP_ADENA));
    }

    private static void grantReward(L2PcInstance player, RewardAmounts amounts, L2Object reference)
    {
        if (amounts.exp() > 0 || amounts.sp() > 0)
            player.addExpAndSp(amounts.exp(), amounts.sp());
        if (amounts.adena() > 0)
            player.addAdena("RuinsOfDespair", amounts.adena(), reference, true);
    }

    private static void grantEnchantReward(L2PcInstance player, L2Object reference)
    {
        if (Rnd.get(100) < 5)
        {
            L2Weapon weapon = player.getActiveWeaponItem();
            int grade = weapon == null ? 0 : weapon.getCrystalType().getId();
            player.addItem("RuinsOfDespair", ENCHANTS[grade], 1, reference, true);
        }
    }

    private void claimIslandRewards(L2PcInstance player)
    {
        List<IslandClaim> rewards = islandClaims.get(player.getObjectId());
        if (rewards == null || rewards.isEmpty())
        {
            player.sendMessage("You have no waiting survival rewards.");
            return;
        }
        Iterator<IslandClaim> iterator = rewards.iterator();
        while (iterator.hasNext())
        {
            IslandClaim claim = iterator.next();
            if (!storeIslandData(claim.key(), null))
                break;
            iterator.remove();
            grantReward(player, claim.amounts(), registrar);
            if (claim.sunrise())
                grantEnchantReward(player, registrar);
            LOG.info("Ruins of Despair: " + player.getName() + " claimed a Talking Island reward.");
        }
        if (rewards.isEmpty())
            islandClaims.remove(player.getObjectId());
    }

    private void payWipeRewards(long now)
    {
        Iterator<WipeReward> iterator = pendingWipeRewards.iterator();
        while (iterator.hasNext())
        {
            WipeReward reward = iterator.next();
            if (now >= reward.expires())
            {
                iterator.remove();
                continue;
            }
            L2PcInstance player = L2World.getInstance().getPlayer(reward.playerId());
            if (player == null || !online(player))
                continue;

            iterator.remove();
            grantReward(player, reward.reward().amounts(), player);
            player.sendMessage("You received " + WIPE_REWARD_PERCENT + "% of your survival reward for rank " + reward.reward().rank()
                + " after clearing " + reward.completedWaves() + " of " + FINAL_WAVE + " waves.");
            LOG.info("Ruins of Despair: " + player.getName() + " received a wipe reward for rank " + reward.reward().rank()
                + " after clearing " + reward.completedWaves() + " waves.");
        }
    }

    private void clearViewers()
    {
        for (L2PcInstance viewer : viewers)
            if (browser(viewer))
                viewer.sendPacket(new PluginEvent("null"));
        viewers.clear();
        dawnUntil = 0;
    }

    private class RegistrarNpc extends L2NpcInstance
    {
        RegistrarNpc()
        {
            super(IdFactory.getInstance().getNextId(), new L2NpcTemplate(template(NpcTable.getInstance().getTemplate(REGISTRAR_MODEL),
                NpcTable.getInstance().getTemplate(REGISTRAR_MODEL), 1, "Despair Registrar", "Ruins of Despair", "L2Npc")));
            setIsInvul(true);
            setIsImmobilized(true);
        }

        private boolean registrationOpen(ArenaClock clock)
        {
            return (ignoreTimeRestrictions ? phase == Phase.IDLE || testSetupOpen() : clock.registrationDay() != -1) && hasArenaGeodata();
        }

        private boolean testSetupOpen()
        {
            return ignoreTimeRestrictions && islandRun && phase == Phase.OPT_OUT && System.currentTimeMillis() < deadline;
        }

        private void showMenu(L2PcInstance player)
        {
            ArenaClock clock = arenaClock();
            String restriction = entryRestriction(player);
            long nextDay = ignoreTimeRestrictions ? clock.day() : clock.day() + GameTimeController.SECONDS_PER_IG_DAY;
            boolean registered = Long.valueOf(nextDay).equals(islandRegistrations.get(player.getObjectId()));
            long count = islandRegistrations.values().stream().filter(day -> day == nextDay).count();
            StringBuilder html = new StringBuilder("<html><body><center><font color=\"LEVEL\">Ruins of Despair</font><br>"
                + "<font color=\"C5A6DD\">Despair Registrar</font></center><br>Fight through <font color=\"LEVEL\">thirteen waves</font> until sunrise.<br>Minimum level: <font color=\"LEVEL\">" + MIN_ENTRY_LEVEL + "</font>.<br><br>");
            if (ignoreTimeRestrictions)
            {
                html.append("<font color=\"FFB86C\">Administrator testing is enabled.</font> The first entry opens a five-minute setup period.<br>");
                if (testSetupOpen())
                    html.append("Setup closes in <font color=\"LEVEL\">").append(Math.max(0, (deadline - System.currentTimeMillis() + 999) / 1000)).append(" seconds</font>.<br>");
            }
            else
                html.append("Registration is open from <font color=\"LEVEL\">11 AM until midnight</font>.<br>At midnight, at least one registered adventurer is required. You will have five minutes to prepare after arrival.<br>");
            html.append(String.format(java.util.Locale.ROOT, "<br>Current game time: <font color=\"LEVEL\">%02d:%02d</font><br>", clock.hour(), clock.minute()));
            if (testSetupOpen())
                html.append("Adventurers in setup: <font color=\"LEVEL\">").append(islandParticipants.size()).append("</font><br><br>");
            else
                html.append(ignoreTimeRestrictions ? "Registered for immediate entry: " : "Registered for tonight: ")
                    .append("<font color=\"LEVEL\">").append(count).append("</font><br><br>");
            if (registered)
            {
                html.append(ignoreTimeRestrictions ? "<font color=\"A6D89A\">You are registered for immediate entry.</font><br>"
                    : "<font color=\"A6D89A\">You are registered.</font> You will be teleported at midnight and returned to your departure location afterward.<br>")
                    .append("<a action=\"bypass -h npc_").append(getObjectId()).append("_cancel\">Cancel registration</a><br>");
                if (restriction != null)
                    html.append("<font color=\"F08080\">").append(restriction).append("</font><br>");
            }
            else if (registrationOpen(clock) && restriction == null)
                html.append("<font color=\"A6D89A\">Registration is open.</font><br><a action=\"bypass -h npc_").append(getObjectId()).append("_register\">")
                    .append(ignoreTimeRestrictions ? "Enter the arena now" : "Register for the midnight event").append("</a><br>");
            else if (registrationOpen(clock))
                html.append("<font color=\"F08080\">").append(restriction).append("</font><br>");
            else
                html.append("<font color=\"F08080\">Registration is currently closed.</font><br>");
            List<IslandClaim> rewards = islandClaims.get(player.getObjectId());
            if (rewards != null && !rewards.isEmpty())
                html.append("<br><font color=\"LEVEL\">Survival rewards</font><br><a action=\"bypass -h npc_").append(getObjectId()).append("_claim\">Claim ").append(rewards.size()).append(" survival reward(s)</a><br>");
            html.append("</body></html>");
            player.sendPacket(new NpcHtmlMessage(getObjectId(), html.toString()));
        }

        @Override
        public void onInteract(L2PcInstance player)
        {
            synchronized (RuinsOfDespair.this)
            {
                if (registrar == this && canInteract(player))
                    showMenu(player);
            }
        }

        @Override
        public void onBypassFeedback(L2PcInstance player, String command)
        {
            synchronized (RuinsOfDespair.this)
            {
                if (registrar != this || !canInteract(player))
                    return;
                int id = player.getObjectId();
                if ("register".equals(command))
                {
                    ArenaClock clock = arenaClock();
                    String restriction = entryRestriction(player);
                    if (restriction != null)
                        player.sendMessage(restriction);
                    else if (!registrationOpen(clock) || !canEnterFromIsland(player) || islandReturns.containsKey(id))
                        player.sendMessage("You cannot register for the Ruins of Despair right now.");
                    else if (testSetupOpen())
                    {
                        if (islandRegistrations.containsKey(id))
                        {
                            if (!storeIslandData("r:" + id, null))
                            {
                                player.sendMessage("Your registration could not be updated.");
                                return;
                            }
                            islandRegistrations.remove(id);
                        }
                        if (admitIslandPlayer(player))
                        {
                            player.sendMessage("You have joined the ongoing Ruins of Despair preparation period.");
                            return;
                        }
                        player.sendMessage("You cannot join this preparation period.");
                    }
                    else
                    {
                        long nextDay = ignoreTimeRestrictions ? clock.day() : clock.registrationDay();
                        if (storeIslandData("r:" + id, Long.toString(nextDay)))
                        {
                            islandRegistrations.put(id, nextDay);
                            player.sendMessage(ignoreTimeRestrictions ? "Registered for immediate entry to the Ruins of Despair."
                                : "Registered for the midnight Ruins of Despair event. Remain online to participate.");
                        }
                        else
                            player.sendMessage("Your registration could not be saved.");
                    }
                }
                else if ("cancel".equals(command))
                {
                    if (storeIslandData("r:" + id, null))
                    {
                        islandRegistrations.remove(id);
                        player.sendMessage("Your Ruins of Despair registration has been cancelled.");
                    }
                }
                else if ("claim".equals(command))
                    claimIslandRewards(player);
                showMenu(player);
            }
        }
    }

    private class RewardNpc extends L2NpcInstance
    {
        RewardNpc()
        {
            super(IdFactory.getInstance().getNextId(), rewardTemplate());
            setIsInvul(true);
            setIsImmobilized(true);
        }

        @Override
        public void onInteract(L2PcInstance player)
        {
            synchronized (RuinsOfDespair.this)
            {
                if (phase != Phase.REWARDS || !rewardNpcs.contains(this) || !canInteract(player))
                    return;
                int id = player.getObjectId();
                ArenaReward reward = winners.get(id);
                if (reward != null && claimed.add(id))
                {
                    grantReward(player, reward.amounts(), this);
                    grantEnchantReward(player, this);
                    player.sendMessage("Your survival reward has been claimed.");
                    LOG.info("Ruins of Despair: " + player.getName() + " claimed rank " + reward.rank() + " on wave " + wave + ".");
                }
                player.sendPacket(new NpcHtmlMessage(getObjectId(), "<html><body>Ruins of Despair<br>Waves cleared: " + completedWaves + "/" + FINAL_WAVE + "<br>Median level: " + originalMedianLevel
                    + "<br><br>" + rankings + "<br>" + (reward == null ? "The top three damage dealers receive rewards." : "Your reward has been claimed.") + "</body></html>"));
            }
        }
    }

    private static L2NpcTemplate rewardTemplate()
    {
        L2NpcTemplate base = NpcTable.getInstance().getTemplate(7008);
        return new L2NpcTemplate(template(base, base, 1, "Survival Keeper", "Ruins of Despair", "L2Npc"));
    }

    private void sendState()
    {
        Set<L2PcInstance> nearby = new HashSet<>();
        List<Participant> top = participants.values().stream()
            .sorted(Comparator.comparingDouble((Participant entry) -> entry.damage).reversed()).limit(3).toList();
        StringBuilder ranks = new StringBuilder("[");
        for (Participant entry : top)
        {
            if (ranks.length() > 1)
                ranks.append(',');
            ranks.append("{\"name\":\"").append(entry.player.getName().replace("\\", "\\\\").replace("\"", "\\\""))
                .append("\",\"damage\":").append((long) entry.damage).append('}');
        }
        ranks.append(']');

        int survivors = living().size();
        int median = originalMedianLevel > 0 ? originalMedianLevel : participantMedianLevel();
        long now = System.currentTimeMillis();
        int remaining = monsters.size() + waveSize - waveSpawned;
        double timeOfDay = nightTimeOfDay(wave, waveSize, remaining);
        for (L2PcInstance player : L2World.getInstance().getAllPlayers())
        {
            if (!browser(player) || !inside(player.getX(), player.getY(), player.getZ(), 2000))
                continue;
            nearby.add(player);
            Participant entry = participants.get(player.getObjectId());
            boolean locked = phase != Phase.OPT_OUT && entry != null && entry.alive;
            boolean participating = entry != null && entry.alive && !player.isDead();
            long seconds = phase == Phase.WAVE ? 0 : Math.max(0, (deadline - now + 999) / 1000);
            String data = "{\"phase\":\"" + phase + "\",\"center\":[" + CENTER_X + "," + CENTER_Y + "," + CENTER_Z
                + "],\"radius\":" + RADIUS_X + ",\"radii\":[" + RADIUS_X + "," + RADIUS_Y + "," + DOME_HEIGHT + "],\"locked\":" + locked + ",\"seconds\":" + seconds
                + ",\"timeOfDay\":" + timeOfDay + ",\"participating\":" + participating
                + ",\"wave\":" + wave + ",\"totalWaves\":" + FINAL_WAVE + ",\"remaining\":" + remaining + ",\"survivors\":" + survivors + ",\"medianLevel\":" + median
                + ",\"ranking\":" + ranks + "}";
            player.sendPacket(new PluginEvent(data));
        }
        for (L2PcInstance player : viewers)
            if (!nearby.contains(player) && browser(player))
                player.sendPacket(new PluginEvent("null"));
        viewers.clear();
        viewers.addAll(nearby);
    }

    private static class PluginEvent extends L2GameServerPacket
    {
        final String topic;
        final String data;

        PluginEvent(String data)
        {
            this(TOPIC, data);
        }

        PluginEvent(String topic, String data)
        {
            this.topic = topic;
            this.data = data;
        }

        @Override
        protected void writeImpl()
        {
            writeC(0xfe);
            writeH(0x7f01);
            writeS(topic);
            writeS(data);
        }

        @Override
        public String getType()
        {
            return "ExPluginEvent";
        }
    }

    @Override
    public synchronized boolean isRegistered(L2PcInstance player)
    {
        Participant entry = participants.get(player.getObjectId());
        return entry != null && entry.alive;
    }

    @Override
    public synchronized void removePlayer(L2PcInstance player)
    {
        Participant entry = participants.get(player.getObjectId());
        if (entry != null)
        {
            endRecovery(entry);
            removeWaveSupport(entry);
            entry.alive = false;
        }
        if (player.getEvent() == this)
        {
            super.removePlayer(player);
            player.setEventTeam(0);
            if (online(player))
                player.broadcastUserInfo();
        }
    }

    @Override
    public synchronized void unload(boolean removeFromList)
    {
        timer.cancel(false);
        finish(false);
        revokeRequiredPlugin();
        pendingTravel.clear();
        registrar.deleteMe();
        instance = null;
        super.unload(removeFromList);
    }

    @Override
    public synchronized void onDie(L2PcInstance player)
    {
        Participant entry = participants.get(player.getObjectId());
        if (entry != null)
            eliminate(entry);
    }

    @Override
    public void onKill(L2PcInstance player, L2PcInstance target) {}

    @Override
    public void onRevive(L2PcInstance player) {}

    @Override
    public boolean isRemovingBuffsOnRespawn() { return false; }

    @Override
    public synchronized boolean useVoicedCommand(String command, L2PcInstance player, String target)
    {
        String action = target == null ? "" : target.trim().toLowerCase();
        if ("leave".equals(action))
        {
            int id = player.getObjectId();
            Participant entry = participants.get(id);
            if (phase != Phase.OPT_OUT && phase != Phase.COUNTDOWN && phase != Phase.WAVE)
                player.sendMessage("There is no active survival event to leave.");
            else if (player.isDead())
                player.sendMessage("You may return to town normally or wait for resurrection when the event ends.");
            else if (entry == null && !islandParticipants.contains(id) && (phase != Phase.OPT_OUT || !inside(player)))
                player.sendMessage("You are not participating in the survival event.");
            else
            {
                removePlayer(player);
                participants.remove(id);
                optedOut.add(id);
                if (islandParticipants.remove(id))
                {
                    PlayerTravel travel = pendingTravel.get(id);
                    if (travel != null && travel.kind() == TravelKind.ENTRY)
                        pendingTravel.remove(id);
                    processIslandReturns();
                }
                else
                    queueTeleport(player, MapRegionManager.getInstance().getTeleToLocation(player, TeleportWhereType.Town), TravelKind.EXIT);
                player.sendMessage("You have withdrawn from the Ruins of Despair and forfeited your event rewards.");
                if (phase == Phase.OPT_OUT)
                    updateParticipants();
                if (living().isEmpty() && !hasPendingAdmissions())
                    finish(wave > 0);
                else
                    sendState();
            }
        }
        else if (player.isGM() && "now".equals(action) && (phase == Phase.OPT_OUT || phase == Phase.COUNTDOWN))
        {
            deadline = Math.min(deadline, System.currentTimeMillis() + NOW_DELAY);
            countdownDuration = NOW_DELAY;
            announce("The current preparation timer has been shortened to five seconds.");
        }
        else if (player.isGM() && ("start".equals(action) || "now".equals(action)))
        {
            if (phase != Phase.IDLE)
                player.sendMessage("The survival event or its reward period is already active.");
            else if (!hasArenaGeodata())
                player.sendMessage("Ruins of Despair requires NPC pathfinding, arena geodata and disabled player geodata.");
            else
                start("now".equals(action), List.of());
        }
        else if (player.isGM() && "stop".equals(action))
            finish(false);
        else if (player.isGM() && "complete".equals(action))
            completeWave(player);
        else if (player.isGM() && "win".equals(action))
            winEvent(player);
        else if (player.isGM() && "ignoretime".equals(action))
        {
            ignoreTimeRestrictions = !ignoreTimeRestrictions;
            player.sendMessage(ignoreTimeRestrictions ? "Ruins of Despair time restrictions disabled. The first entry from the Talking Island NPC starts a five-minute setup period."
                : "Ruins of Despair normal registration hours and midnight schedule restored.");
        }
        else
            player.sendMessage("Ruins of Despair: " + phase + ", wave " + wave + ", " + living().size() + " survivors. "
                + (player.isGM() ? "Commands: .despair start, .despair now, .despair complete, .despair win, .despair ignoretime, .despair stop, .despair leave." : "Use .despair leave to withdraw and forfeit your rewards."));
        return true;
    }

    @Override
    public String[] getVoicedCommandList()
    {
        return new String[] {"despair"};
    }
}
