package io.github.willywonka125.SignolegisRPG;


import org.bukkit.entity.Entity;
import io.github.willywonka125.SignolegisRPG.worlds.WorldRemoval;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

import io.github.willywonka125.SignolegisRPG.chests.ChestEditorHolder;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.handlers.ChestAccessListener;
import io.github.willywonka125.SignolegisRPG.handlers.ChestHandler;
import io.github.willywonka125.SignolegisRPG.handlers.ChestInteractionListener;
import io.github.willywonka125.SignolegisRPG.handlers.ChestProtectionListener;
import io.github.willywonka125.SignolegisRPG.handlers.MenuListener;
import io.github.willywonka125.SignolegisRPG.handlers.PlaceProgressTracker;
import io.github.willywonka125.SignolegisRPG.handlers.QuestListener;
import io.github.willywonka125.SignolegisRPG.givers.AnchorGivers;
import io.github.willywonka125.SignolegisRPG.givers.AnchorNpc;
import io.github.willywonka125.SignolegisRPG.givers.GiversCommand;
import io.github.willywonka125.SignolegisRPG.handlers.QuestNPCListener;
import io.github.willywonka125.SignolegisRPG.quests.generated.GenCommand;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.integration.places.PlacesSetup;
import io.github.willywonka125.SignolegisRPG.quests.QuestAdminCommand;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.QuestMarkers;
import io.github.willywonka125.SignolegisRPG.quests.QuestWaypoints;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.worldgen.OldSwgMigration;
import io.github.willywonka125.SignolegisRPG.worldgen.WorldGen;
import io.github.willywonka125.SignolegisRPG.progression.LevelCommand;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.quests.QuestItems;
import io.github.willywonka125.SignolegisRPG.quests.bosses.BossFights;
import io.github.willywonka125.SignolegisRPG.quests.mobs.KillEncounters;
import io.github.willywonka125.SignolegisRPG.quests.mobs.MobGuards;
import io.github.willywonka125.SignolegisRPG.quests.bosses.FindSpots;
import io.github.willywonka125.SignolegisRPG.progression.Progression;
import io.github.willywonka125.SignolegisRPG.quests.QuestNotifier;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.quests.editor.QuestEditor;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.PendingCommand;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import io.github.willywonka125.SignolegisRPG.util.ChestStateFile;
import io.github.willywonka125.SignolegisRPG.util.DataFile;
import io.github.willywonka125.SignolegisRPG.util.GeneralUtil;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.StringUtil;

import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;
import io.github.willywonka125.SignolegisRPG.quests.Quest;

public class Signolegis extends JavaPlugin implements TabCompleter {
	

	private DataFile df = null;
	private ChestStateFile csf = null;
	private LoreRegister r = null;
	private Quests q = null;
	private GeneralUtil gu = null;
	private ChestRegister cr = null;
	private QuestRegister qr = null;
	private QuestManager qm = null;
	private QuestAdminCommand questAdmin = null;
	private QuestEditor questEditor = null;
	private Places places = null;
	private GeneratedQuests generatedQuests = null;
	private GenCommand genCommand = null;
	private AnchorGivers anchorGivers = null;
	private GiversCommand giversCommand = null;

	// Event Listeners
	private ChestHandler ch = null;
	private MenuListener ml = null;
	private ChestProtectionListener chestProtectionListener = null;
	private ChestInteractionListener chestInteractionListener = null;
	private ChestAccessListener chestAccessListener = null;
	private QuestListener questListener = null;
	private QuestNPCListener questNPCListener = null;
	private QuestNotifier questNotifier = null;
	private QuestMarkers questMarkers = null;
	private QuestWaypoints questWaypoints = null;
	private Progression progression = null;
	private Levels levels = null;
	private io.github.willywonka125.SignolegisRPG.skills.Skills skills = null;
	private io.github.willywonka125.SignolegisRPG.skills.Abilities skillAbilities = null;
	private io.github.willywonka125.SignolegisRPG.progression.LevelRewards levelRewards = null;
	private QuestItems questItems = null;
	private BossFights bossFights = null;
	private MobGuards mobGuards = null;
	private KillEncounters killEncounters = null;
	private io.github.willywonka125.SignolegisRPG.combat.PlayerStats playerStats = null;
	private io.github.willywonka125.SignolegisRPG.combat.MobLevels mobLevels = null;
	private io.github.willywonka125.SignolegisRPG.combat.MobEffects mobEffects = null;
	private io.github.willywonka125.SignolegisRPG.combat.CombatListener combatListener = null;
	private FindSpots findSpots = null;
	private Gear gear = null;
	private io.github.willywonka125.SignolegisRPG.quests.DeliveryScreen deliveryScreen = null;
	private io.github.willywonka125.SignolegisRPG.quests.PayScreen payScreen = null;
	private io.github.willywonka125.SignolegisRPG.visual.ItemAnimator itemAnimator;
	private final io.github.willywonka125.SignolegisRPG.progression.EnchantMenu enchantMenu = new io.github.willywonka125.SignolegisRPG.progression.EnchantMenu(this);
	private final io.github.willywonka125.SignolegisRPG.progression.GearUpgrades gearUpgrades = new io.github.willywonka125.SignolegisRPG.progression.GearUpgrades(this);
	private final io.github.willywonka125.SignolegisRPG.combat.GearListener gearListener = new io.github.willywonka125.SignolegisRPG.combat.GearListener(this);
	private LevelCommand levelCommand = null;
	private WorldGen worldGen = null;
	/** Player data in SQLite; null when features.database is off or the database couldn't open. */
	private io.github.willywonka125.SignolegisRPG.core.PlayerStore playerStore = null;
	private io.github.willywonka125.SignolegisRPG.core.AdminTools adminTools = null;
	private io.github.willywonka125.SignolegisRPG.core.ExploitGuards exploitGuards = null;
	private io.github.willywonka125.SignolegisRPG.cities.Cities cities = null;
	private io.github.willywonka125.SignolegisRPG.progress.Collections collections = null;
	private io.github.willywonka125.SignolegisRPG.progress.Reputation reputation = null;
	private io.github.willywonka125.SignolegisRPG.progress.Story story = null;
	private io.github.willywonka125.SignolegisRPG.progress.Parties parties = null;
	private io.github.willywonka125.SignolegisRPG.progress.Dungeons dungeons = null;
	private io.github.willywonka125.SignolegisRPG.progress.Elites elites = null;
	private io.github.willywonka125.SignolegisRPG.progress.Accessories accessories = null;
	private io.github.willywonka125.SignolegisRPG.progress.Perks perks = null;
	private io.github.willywonka125.SignolegisRPG.progress.Forge forge = null;
	private io.github.willywonka125.SignolegisRPG.progress.Events events = null;
	private io.github.willywonka125.SignolegisRPG.progress.Bounties bounties = null;
	private io.github.willywonka125.SignolegisRPG.progress.BossKeys bossKeys = null;
	private io.github.willywonka125.SignolegisRPG.progress.Market market = null;

	// Theme!
	ChatColor notYetColor = ChatColor.DARK_RED;
	ChatColor errorColor = ChatColor.RED;
	
	// Pending Commands
	private final HashMap<UUID, PendingCommand> pendingCommands = new HashMap<>();
	private static final long CONFIRM_TIMEOUT_MS = 30_000;

@Override
public void onLoad() {
		// The world generator starts here: worlds can begin generating before onEnable.
		OldSwgMigration.run(this); // TEMPORARY: copies plugins/SettlementsWorldGen once (see the class)
		worldGen = new WorldGen(this, getFile());
}

/** Multiverse: /mv create <name> normal -g SignolegisRPG */
@Override
public org.bukkit.generator.ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
		return worldGen.generator();
}

public void onEnable() {
	
		//Check first for Citizen
		if(getServer().getPluginManager().getPlugin("Citizens") == null || getServer().getPluginManager().getPlugin("Citizens").isEnabled() == false) {
			getLogger().log(Level.SEVERE, "Citizens 2.0 not found or not enabled");
			getServer().getPluginManager().disablePlugin(this);	
			return;
		}
		
		//Create config.yml if it nodes not already exist.
		saveDefaultConfig();
		// Add settings introduced by newer versions (e.g. swg) to an existing config.yml, with their defaults.
		getConfig().options().copyDefaults(true);
		saveConfig();

		// World generator commands, surveys and map markers.
		worldGen.enable();
		// Generated places for quests, or NoPlaces if swg.enabled is false. Needs config.yml.
		places = PlacesSetup.setup(this);

		//Setup the DataFile next, so constructors can access it.
		df = new DataFile(this);
		df.saveDefaultData();
	
		// Setup ChestStateFile next, so constructors can access it.
		csf = new ChestStateFile(this);
		csf.reload();
		
		//Setup config.yml sections if they are not already present.
		if (!getConfig().isConfigurationSection("menus")) { getConfig().createSection("menus"); };
		if (!getConfig().isConfigurationSection("test")) { getConfig().createSection("test"); };
	
		// Before anything that loads player data.
		if (getConfig().getBoolean("features.database", true)) {
			try {
				playerStore = io.github.willywonka125.SignolegisRPG.core.PlayerStore.open(getDataFolder(), getLogger());
			} catch (Exception ex) {
				getLogger().log(Level.SEVERE, "The player database couldn't be opened. Player data will be saved to the YAML files as before.", ex);
			}
		}
		adminTools = new io.github.willywonka125.SignolegisRPG.core.AdminTools(this);

		// Costructors
		cr = new ChestRegister(this, df);
		r = new LoreRegister(this, df);
		// Quests: register (quest files) first, then the manager, then everything that uses them.
		qr = new QuestRegister(this);
		qr.loadAll();
		qm = new QuestManager(this);
		// Generated quests load before anything uses quests (players' active generated quests must exist).
		generatedQuests = new GeneratedQuests(this);
		generatedQuests.load();
		questEditor = new QuestEditor(this);
		questAdmin = new QuestAdminCommand(this);
		genCommand = new GenCommand(this);
		anchorGivers = new AnchorGivers(this);
		generatedQuests.startActorTask();
		giversCommand = new GiversCommand(this);
		questListener = new QuestListener(this);
		questNPCListener = new QuestNPCListener(this);
		deliveryScreen = new io.github.willywonka125.SignolegisRPG.quests.DeliveryScreen(this);
		payScreen = new io.github.willywonka125.SignolegisRPG.quests.PayScreen(this);
		questNotifier = new QuestNotifier(this);
		questMarkers = new QuestMarkers(this);
		questWaypoints = new QuestWaypoints(this);
		progression = new Progression(this);
		levels = new Levels(this, progression);
		levelRewards = new io.github.willywonka125.SignolegisRPG.progression.LevelRewards(this);
		questItems = new QuestItems(this);
		mobGuards = new MobGuards(this);
		bossFights = new BossFights(this);
		killEncounters = new KillEncounters(this, mobGuards);
		findSpots = new FindSpots(this);
		gear = new Gear(this, progression);
		playerStats = new io.github.willywonka125.SignolegisRPG.combat.PlayerStats(this);
		mobLevels = new io.github.willywonka125.SignolegisRPG.combat.MobLevels(this, progression);
		combatListener = new io.github.willywonka125.SignolegisRPG.combat.CombatListener(this, playerStats, mobLevels);
		levelCommand = new LevelCommand(this);
		skills = new io.github.willywonka125.SignolegisRPG.skills.Skills(this);
		var gatheringSkills = new io.github.willywonka125.SignolegisRPG.skills.GatheringSkills(this, skills);
		var combatSkills = new io.github.willywonka125.SignolegisRPG.skills.CombatSkills(this, skills);
		skillAbilities = new io.github.willywonka125.SignolegisRPG.skills.Abilities(this, skills, gatheringSkills, combatSkills);
		gatheringSkills.setAbilities(skillAbilities);
		combatSkills.setAbilities(skillAbilities);
		q = new Quests(this);
		collections = new io.github.willywonka125.SignolegisRPG.progress.Collections(this, gatheringSkills::isPlaced);
		getServer().getPluginManager().registerEvents(collections, this);
		collections.start();
		reputation = new io.github.willywonka125.SignolegisRPG.progress.Reputation(this);
		story = new io.github.willywonka125.SignolegisRPG.progress.Story(this);
		getServer().getPluginManager().registerEvents(story, this);
		getCommand("story").setExecutor(story);
		story.start();
		parties = new io.github.willywonka125.SignolegisRPG.progress.Parties(this);
		getServer().getPluginManager().registerEvents(parties, this);
		getCommand("party").setExecutor(parties);
		parties.start();
		dungeons = new io.github.willywonka125.SignolegisRPG.progress.Dungeons(this);
		getServer().getPluginManager().registerEvents(dungeons, this);
		getCommand("dungeon").setExecutor(dungeons);
		dungeons.start();
		elites = new io.github.willywonka125.SignolegisRPG.progress.Elites(this);
		getServer().getPluginManager().registerEvents(elites, this);
		elites.start();
		accessories = new io.github.willywonka125.SignolegisRPG.progress.Accessories(this);
		getServer().getPluginManager().registerEvents(accessories, this);
		perks = new io.github.willywonka125.SignolegisRPG.progress.Perks(this);
		getServer().getPluginManager().registerEvents(perks, this);
		forge = new io.github.willywonka125.SignolegisRPG.progress.Forge(this);
		events = new io.github.willywonka125.SignolegisRPG.progress.Events(this);
		getServer().getPluginManager().registerEvents(events, this);
		getCommand("event").setExecutor(events);
		events.start();
		bounties = new io.github.willywonka125.SignolegisRPG.progress.Bounties(this);
		getServer().getPluginManager().registerEvents(bounties, this);
		getCommand("bounty").setExecutor(bounties);
		bounties.start();
		bossKeys = new io.github.willywonka125.SignolegisRPG.progress.BossKeys(this);
		getServer().getPluginManager().registerEvents(bossKeys, this);
		bossKeys.start();
		market = new io.github.willywonka125.SignolegisRPG.progress.Market(this);
		gu = new GeneralUtil(this);
		ch = new ChestHandler(this);
		ml = new MenuListener(this);
		chestProtectionListener = new ChestProtectionListener(this);
		chestInteractionListener = new ChestInteractionListener(this);
		chestAccessListener = new ChestAccessListener(this);
	
		//Register Commands
		getCommand("quests").setExecutor(q);
		getCommand("quests").setTabCompleter(q);
		getCommand("level").setExecutor(new io.github.willywonka125.SignolegisRPG.progression.LevelInfoCommand(this));
		var skillsCommand = new io.github.willywonka125.SignolegisRPG.skills.SkillsCommand(skills,
				new io.github.willywonka125.SignolegisRPG.skills.SkillInfo(this, skills, skillAbilities));
		getCommand("skills").setExecutor(skillsCommand);
		getCommand("skills").setTabCompleter(skillsCommand);
		getCommand("stats").setExecutor(new io.github.willywonka125.SignolegisRPG.combat.StatsCommand(this, playerStats));
		getCommand("signo").setTabCompleter(this);
		var mainMenu = new io.github.willywonka125.SignolegisRPG.core.MainMenu(this);
		getCommand("menu").setExecutor(mainMenu);
		getServer().getPluginManager().registerEvents(mainMenu, this);
		cities = new io.github.willywonka125.SignolegisRPG.cities.Cities(this);
		getCommand("services").setExecutor(cities);
		getServer().getPluginManager().registerEvents(cities, this);
		cities.start();
		exploitGuards = new io.github.willywonka125.SignolegisRPG.core.ExploitGuards(this);
		getServer().getPluginManager().registerEvents(exploitGuards, this);
		getLogger().info("SignolegisRPG is starting");
		getServer().getPluginManager().registerEvents(ch, this);
		getServer().getPluginManager().registerEvents(gu, this);
		getServer().getPluginManager().registerEvents(ml, this);
		getServer().getPluginManager().registerEvents(chestProtectionListener, this);
		getServer().getPluginManager().registerEvents(chestInteractionListener, this);
		getServer().getPluginManager().registerEvents(chestAccessListener, this);
		getServer().getPluginManager().registerEvents(questListener, this);
		getServer().getPluginManager().registerEvents(questNPCListener, this);
		getServer().getPluginManager().registerEvents(questNotifier, this);
		getServer().getPluginManager().registerEvents(questMarkers, this);
		getServer().getPluginManager().registerEvents(questWaypoints, this);
		getServer().getPluginManager().registerEvents(levels, this);
		getServer().getPluginManager().registerEvents(skills, this);
		getServer().getPluginManager().registerEvents(gatheringSkills, this);
		getServer().getPluginManager().registerEvents(combatSkills, this);
		getServer().getPluginManager().registerEvents(skillAbilities, this);
		getServer().getPluginManager().registerEvents(new io.github.willywonka125.SignolegisRPG.skills.CraftingSkills(this, skills), this);
		getServer().getPluginManager().registerEvents(enchantMenu, this);
		getServer().getPluginManager().registerEvents(deliveryScreen, this);
		getServer().getPluginManager().registerEvents(payScreen, this);
		getServer().getPluginManager().registerEvents(levelRewards, this);
		getServer().getPluginManager().registerEvents(questItems, this);
		getServer().getPluginManager().registerEvents(mobGuards, this);
		getServer().getPluginManager().registerEvents(bossFights, this);
		getServer().getPluginManager().registerEvents(mobLevels, this);
		mobEffects = new io.github.willywonka125.SignolegisRPG.combat.MobEffects(this, mobLevels);
		getServer().getPluginManager().registerEvents(mobEffects, this);
		getServer().getPluginManager().registerEvents(combatListener, this);
		getServer().getPluginManager().registerEvents(gearUpgrades, this);
		// Particles that swirl toward whoever is holding Arcane Essence; only they see them.
		new io.github.willywonka125.SignolegisRPG.visual.EssenceSwirl(this, gearUpgrades::isEssence).start();
		// Animated item names (Arcane Essence ripples purple/blue) need ProtocolLib; without it the static gradient shows.
		if (getConfig().getBoolean("visual.animated_names.enabled", true) && getServer().getPluginManager().isPluginEnabled("ProtocolLib")) {
			try {
				itemAnimator = new io.github.willywonka125.SignolegisRPG.visual.ItemAnimator(this);
				itemAnimator.add(new io.github.willywonka125.SignolegisRPG.visual.ItemAnimator.Animated() {
					@Override
					public boolean matches(org.bukkit.inventory.ItemStack item) {
						return gearUpgrades.isEssence(item);
					}

					@Override
					public String name(long millis) {
						return io.github.willywonka125.SignolegisRPG.visual.ItemAnimator.wave("Arcane Essence", 0xB05CFF, 0x4C6FFF, millis,
								Math.max(200, getConfig().getLong("visual.animated_names.period_ms", 2400)),
								getConfig().getDouble("visual.animated_names.ripple", 0.55));
					}
				});
				itemAnimator.start();
			} catch (Throwable t) {
				getLogger().warning("Animated item names are off (ProtocolLib problem): " + t);
				itemAnimator = null;
			}
		}
		getServer().getPluginManager().registerEvents(new io.github.willywonka125.SignolegisRPG.progression.GearLoot(this), this);
		getServer().getPluginManager().registerEvents(gearListener, this);
		getServer().getPluginManager().registerEvents(killEncounters, this);
		getServer().getPluginManager().registerEvents(questEditor, this);
		getServer().getPluginManager().registerEvents(generatedQuests, this);
		getServer().getPluginManager().registerEvents(anchorGivers, this);
		getServer().getPluginManager().registerEvents(new WorldRemoval(this), this);
	   
	   //Citizens Setup
	   net.citizensnpcs.api.CitizensAPI.getTraitFactory().registerTrait(net.citizensnpcs.api.trait.TraitInfo.create(QuestNPC.class).withName("QuestNPC"));
	   net.citizensnpcs.api.CitizensAPI.getTraitFactory().registerTrait(net.citizensnpcs.api.trait.TraitInfo.create(AnchorNpc.class).withName(AnchorNpc.NAME));
	   
	   //Load chests
	   cr.loadAll();

	   // Quest progress for online players (after /reload) + live-objective and autosave tasks
	   qm.start();
	   questNotifier.start();
	   questMarkers.start();
	   questWaypoints.start();
	   levels.start();
	   skills.start();
	   getServer().getScheduler().runTaskTimer(this, () -> {
		   skillAbilities.tick();
		   gatheringSkills.tick();
		   combatSkills.tick();
	   }, 20L, 20L);
	   bossFights.start();
	   playerStats.start();
	   mobEffects.start();
	   mobLevels.start();
	   killEncounters.start();
	   findSpots.start();
	   generatedQuests.start();
	   anchorGivers.start();
	   new PlaceProgressTracker(this).start();
	   // Next tick, once every plugin is enabled and Multiverse has loaded its worlds:
	   // warn about ENTER objectives whose place can't be found.
	   getServer().getScheduler().runTask(this, qr::checkPlaces);
	   
	   getLogger().info("SignolegisRPG has started.");
   }

   public void onDisable() {
	   if (deliveryScreen != null) deliveryScreen.closeAll(); // items in open hand-in screens go back
	   if (worldGen != null) worldGen.disable(); // saves survey and place data
	   if (df == null) {
		   return; // onEnable stopped early (e.g. Citizens missing), so there is nothing to save
	   }
	   this.saveConfig(); //I think this makes the plugin unable to accept config changes made while running
	   df.saveDataFile();
	   chestInteractionListener.undoAll(); // take-only/put-only chests still open: undo before saving
	   ch.saveOpenInventories();
	   if (bossFights != null) bossFights.stop(); // bosses and minions vanish
	   if (killEncounters != null) killEncounters.stop(); // so do KILL encounter mobs
	   if (mobEffects != null) mobEffects.stop();
	   if (mobLevels != null) mobLevels.stop();
	   if (skills != null) skills.stop();
	   if (generatedQuests != null) generatedQuests.shutdown();
	   if (anchorGivers != null) anchorGivers.flush();
	   if (qm != null) qm.shutdown();
	   if (questMarkers != null) questMarkers.removeAll();
	   if (questEditor != null) questEditor.saveDrafts(); // unsaved editor drafts survive the restart
	   if (events != null) events.stop();
	   if (bounties != null) bounties.stop();
	   if (bossKeys != null) bossKeys.stop();
	   if (dungeons != null) dungeons.stop();
	   if (parties != null) parties.stop();
	   if (story != null) story.stop();
	   if (collections != null) collections.saveDirty();
	   if (playerStore != null) playerStore.close(); // waits for the last saves
	   getLogger().info("Config changes made while the server is running will not be accepted.");
	   getLogger().info("However, you may do /sg reload to load them while it runs.");
   }
   
   /**
    * Stitches together String[] elements, beginning with index num, and returns them as a space-separated string. 
    * Useful for multi-word names.
    * @param args The String[] object to combine.
    * @param num Starting index 
    * @return Space-separated, combined args.
    */
   public String getArgs(String[] args, int num){ 
	    StringBuilder sb = new StringBuilder(); //We make a String Builder
	    for(int i = num; i < args.length; i++) { //We get all the arguments with a for loop
	        if (args[i].isEmpty()) {
	            continue; // double spaces give empty args: skip them, so "a  b" and "a b" are the same name
	        }
	        sb.append(args[i]).append(" "); //We add the argument and the space
	    }
	    return sb.toString().trim(); //We return the message
	} 

   
   public String[] help = {
		   Chat.title("Signolegis admin commands"),
		   Chat.cmd("/sg help", "Show this list."),
		   Chat.cmd("/sg ll, listlores", "Browse registered lore books."),
		   Chat.cmd("/sg rl, registerlore <name>", "Register the book in your hand."),
		   Chat.cmd("/sg gl, getlore <name>", "Get a copy of a lore book."),
		   Chat.cmd("/sg dl, deletelore <name>", "Delete a lore book."),
		   Chat.cmd("/sg rc, registerchest <name>", "Register the chest you're looking at."),
		   Chat.cmd("/sg dc, deletechest [name]", "Unregister the chest you're looking at, or one by name."),
		   Chat.cmd("/sg lc, listchests", "Browse registered chests."),
		   Chat.cmd("/sg ce, chesteditor", "Edit the chest you're looking at."),
		   Chat.cmd("/sg rr, resetrefills", "Restart the refills of the chest you're looking at."),
		   Chat.cmd("/sg q, quest", "Quest admin: edit, reload, list, here, start, reset."),
		   Chat.cmd("/sg nq, npcquest", "Quests the selected NPC offers: add, remove, pool, list."),
		   Chat.cmd("/sg gen", "Generated quests: templates, generate, offers, list, refresh."),
		   Chat.cmd("/sg givers", "Quest givers in generated places: here, fill, reset, clear, list."),
		   Chat.cmd("/sg level [player]", "Level, XP, power and zone. Also: set, give, zone."),
		   Chat.cmd("/sg gear [level <n>|clear]", "Gear level of the item in your hand."),
		   Chat.cmd("/sg fb, feedback <text>", "Add a note to feedback.txt, with time and position."),
		   Chat.cmd("/sg reload", "Reload config, data, chest state, quests and worldgen.yml."),
		   Chat.cmd("/swg", "World generator commands.")
   };
   
   
   @Override
   public boolean onCommand(CommandSender sender, Command cmd, String commandlabel, String[] args) {
       if (adminTools != null && adminTools.handle(sender, args)) {
           return true;
       }
       if (!(sender instanceof Player player)) {
           // The console confirms things too (e.g. removing a world).
           if (args.length > 0 && args[0].equalsIgnoreCase("confirm")) {
               confirm(sender);
               return true;
           }
           Chat.error(sender, "Only players can use this command.");
           return true;
       }

       // Empty args, "help", "?" and unknown subcommands all fall through to default
       String sub = args.length > 0 ? args[0].toLowerCase() : "";

       switch (sub) {
           case "registerlore", "rl" -> {
               if (args.length < 2) {
                   Chat.usage(player, "/sg registerlore <name>");
                   return true;
               }
               ItemStack book = player.getInventory().getItemInMainHand();
               if (book.getType() != Material.WRITTEN_BOOK) {
                   Chat.error(player, "Hold a written book to register it.");
                   return true;
               }
               r.registerLore(getArgs(args, 1), book, player); // Supports names with spaces
           }

           case "listlores", "ll" -> r.openLoreMenu(player);

           case "getlore", "gl" -> {
               if (args.length < 2) {
                   Chat.usage(player, "/sg getlore <name>");
                   return true;
               }
               String loreName = getArgs(args, 1);
               if (!r.isLoreRegistered(loreName)) {
                   Chat.error(player, "No lore book is called '" + loreName + "'. See /sg listlores.");
                   return true;
               }
               player.getInventory().addItem(r.getLore(loreName));
               Chat.ok(player, "Gave you a copy of " + loreName + ".");
           }
           
           // Utilizes PendingCommand
           case "deletelore", "dl" -> {
    		   if (args.length < 2) {
                   Chat.usage(player, "/sg deletelore <name>");
                   return true;
               }
    		   
    		   String loreName = getArgs(args, 1);
    		   if (!r.isLoreRegistered(loreName)) {
    			   Chat.error(player, "No lore book is called '" + loreName + "'. See /sg listlores.");
                   return true;
    		   }

    		   Runnable action = () -> {
    			   Chat.send(player, r.deleteLore(loreName));
    		   };
    		   queueConfirm(player, action, "delete lore " + loreName, "Delete lore book '" + loreName + "'? This can't be undone.");
    		   return true;
           }

           case "registerchest", "rc" -> {
               if (args.length < 2) {
                   Chat.usage(player, "/sg registerchest <name>");
                   return true;
               }
               Block target = player.getTargetBlock(null, 100);
               Chat.send(player, cr.registerChest(target, getArgs(args, 1)));
           }

           //Utilizes PendingCommand
           case "deletechest", "dc" -> {
        	   Runnable action;
        	   String description;
        	   
        	   //Check if a name was specified
        	   if (args.length > 1) {
        		   String name = getArgs(args, 1);
        		   List<String> keys = cr.findKeysByName(name);
        		   if (keys.isEmpty()) {
        			   Chat.error(player, "No chest is registered as '" + name + "'.");
        			   return true;
        		   } else if (keys.size() > 1) {
        			   Chat.block(player, ChatColor.RED + "" + keys.size() + " chests are registered as '" + name + "':",
        					   ChatColor.GRAY + String.join("; ", keys),
        					   ChatColor.RED + "Look at the one to delete and run /sg dc.");
        			   return true;
        		   } else {
        			   action = () -> {
        				   Chat.send(player, cr.deleteChest(name));
        			   };
        			   description = "delete chest "+ name + " at " + keys.get(0);
        		   }
        	   } else {
        		   //No name given, instead try to delete chest player is looking at.
        		   Block target = player.getTargetBlock(null, 100);
        		   if (target.getType() != Material.CHEST && target.getType() != Material.TRAPPED_CHEST) {
        			   Chat.error(player, "You aren't looking at a chest.");
        			   return true;
        		   }
        		   if (!cr.isChestRegistered(target)) {
        			   Chat.error(player, "This chest isn't registered.");
        			   return true;
        		   }
        		   // When we get to this point, we know the chest is registered.
        		   String registeredChestName = cr.getChestName(target);
        		   action = () -> {
        			   Chat.send(player, cr.deleteChest(target));
        		   };
        		   description = "delete chest " + registeredChestName;
        	   }
    		   queueConfirm(player, action, description, "Unregister this chest? Its saved contents are deleted. This can't be undone.");
    		   return true;

           }
           
           case "listchests", "lc" -> {
        	   cr.openChestMenu(player);
           }
           
           case "chesteditor", "ce" -> {
        	   Block target = player.getTargetBlock(null, 100);
    		   if (target.getType() != Material.CHEST && target.getType() != Material.TRAPPED_CHEST) {
    			   Chat.error(player, "You aren't looking at a chest.");
    			   return true;
    		   }
    		   String key = cr.findRegisteredKey(target);
    		   if (key == null) { 
    			   Chat.error(player, "This chest isn't registered."); 
    			   return true;
    			   }
    		   ChestEditorHolder editMenu = new ChestEditorHolder(this, cr.getChest(key));
    		   player.openInventory(editMenu.getInventory());
           }
           
           case "resetrefills", "rr" -> {
        	   Block target = player.getTargetBlock(null, 100);
        	   String key = cr.findRegisteredKey(target);
        	   if (key == null) {
        		   Chat.error(player, "You aren't looking at a registered chest.");
        		   return true;
        	   }
        	   int owners = csf.resetRefills(key);
        	   Chat.ok(player, "Restarted refills of '" + cr.getChest(key).getName() + "' for "
        			   + owners + " owner(s). Stored contents were kept.");
           }

           case "feedback", "fb" -> {
        	   String text = getArgs(args, 1);
        	   if (text.isEmpty()) {
        		   Chat.usage(player, "/sg feedback <what you noticed>");
        		   return true;
        	   }
        	   org.bukkit.Location loc = player.getLocation();
        	   String line = java.time.LocalDateTime.now().withNano(0).toString().replace('T', ' ')
        			   + " | " + player.getName() + " | " + loc.getWorld().getName() + " " + loc.getBlockX() + ", "
        			   + loc.getBlockY() + ", " + loc.getBlockZ() + " | " + text + System.lineSeparator();
        	   java.io.File file = new java.io.File(getDataFolder(), "feedback.txt");
        	   try {
        		   java.nio.file.Files.writeString(file.toPath(), line, java.nio.charset.StandardCharsets.UTF_8,
        				   java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        		   Chat.ok(player, "Saved to feedback.txt.");
        	   } catch (java.io.IOException ex) {
        		   getLogger().log(Level.WARNING, "Could not write feedback.txt", ex);
        		   Chat.error(player, "Couldn't save the feedback. See the console.");
        	   }
           }

           case "quest", "q" -> questAdmin.handleQuest(player, args);

           case "npcquest", "nq" -> questAdmin.handleNpcQuest(player, args);

           case "gen" -> genCommand.handle(player, args);
           case "givers" -> giversCommand.handle(player, args);
           case "level", "lvl" -> levelCommand.handleLevel(player, args);
           case "gear" -> levelCommand.handleGear(player, args);

           case "confirm" -> confirm(player);
           
           case "reload" -> {
        	   deliveryScreen.closeAll(); // what they ask for may be about to change
        	   // Close per-player/per-group chests first (saving them), so nothing open goes stale.
        	   for (RegisteredChest chest : cr.getChests()) {
        		   ch.closeVirtual(chest.getKey());
        	   }
        	   reloadConfig();
        	   df.reloadDataFile();
        	   csf.reload();
        	   cr.loadAll();
        	   String quests = questAdmin.reloadQuests();
        	   worldGen.reloadGenConfig();
        	   Chat.block(player,
        			   ChatColor.GREEN + "Reloaded config.yml, data.yml and chest_state.yml (" + cr.getChests().size() + " chests).",
        			   ChatColor.GREEN + quests,
        			   ChatColor.GREEN + "Reloaded worldgen.yml. Only new chunks use the changes.",
        			   ChatColor.GRAY + "swg.enabled and swg.worlds need a server restart.");
           }

           default -> Chat.block(player, help);
       }

       return true;
   }
   
   /**
    * Queues an action that runs when the player types /sg confirm (for actions outside onCommand, e.g. menus).
    * Replaces any action the player already had queued.
    * @param player Who must confirm: a player, or the console.
    * @param action What to do on confirm.
    * @param description Short description, shown on confirm (e.g. "switch chest X to SHARED").
    * @param warning Warning shown now, before the "To confirm" line.
    */
   public void queueConfirm(CommandSender player, Runnable action, String description, String warning) {
	   PendingCommand pcmd = pendingCommands.put(confirmId(player),
			   new PendingCommand(confirmId(player), System.currentTimeMillis(), action, description));
	   Chat.Lines lines = Chat.lines();
	   if (pcmd != null) {
		   lines.add(ChatColor.GRAY + "Replaced your earlier request to " + pcmd.getDescription() + ".");
	   }
	   lines.add(ChatColor.RED + warning);
	   TextComponent confirm = new TextComponent("[Confirm]");
	   confirm.setColor(net.md_5.bungee.api.ChatColor.RED);
	   confirm.setBold(true);
	   confirm.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sg confirm"));
	   confirm.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text("Click to " + description)));
	   TextComponent tail = new TextComponent(" or type /sg confirm within " + CONFIRM_TIMEOUT_MS / 1000 + "s.");
	   tail.setColor(net.md_5.bungee.api.ChatColor.GRAY);
	   lines.add(confirm, tail);
	   lines.send(player);
   }

   /** Players confirm for themselves; the console (and remote console) share one slot. */
   private static UUID confirmId(CommandSender sender) {
	   return sender instanceof Entity e ? e.getUniqueId() : new UUID(0, 0);
   }

   /** /sg confirm: runs what the sender has waiting. */
   private void confirm(CommandSender sender) {
	   // Get the PendingCommand and remove it in one line!
	   PendingCommand pcmd = pendingCommands.remove(confirmId(sender));
	   if (pcmd == null) {
		   Chat.error(sender, "Nothing is waiting to be confirmed.");
		   return;
	   }
	   if (System.currentTimeMillis() - pcmd.getTimestamp() > CONFIRM_TIMEOUT_MS) {
		   Chat.error(sender, "That confirmation expired. Run the command again.");
		   return;
	   }
	   Chat.ok(sender, "Confirmed: " + ChatColor.WHITE + pcmd.getDescription());
	   pcmd.getCommand().run();
   }

   // -- Tab completion -----------------------------

   private static final List<String> SUBCOMMANDS = List.of("help", "listlores", "registerlore", "getlore", "deletelore",
		   "registerchest", "deletechest", "listchests", "chesteditor", "resetrefills", "quest", "npcquest", "gen",
		   "givers", "level", "gear", "feedback", "selftest", "coins", "shopcheck", "reload", "confirm");

   @Override
   public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
	   List<String> options = new ArrayList<>();
	   String sub = args[0].toLowerCase();
	   if (args.length == 1) {
		   options.addAll(SUBCOMMANDS);
	   } else if (args.length == 2) {
		   switch (sub) {
		   case "getlore", "gl", "deletelore", "dl" -> options.addAll(loreNames());
		   case "deletechest", "dc" -> cr.getChests().forEach(c -> options.add(c.getName()));
		   case "quest", "q" -> options.addAll(List.of("edit", "template", "reload", "list", "here", "start", "reset"));
		   case "npcquest", "nq" -> options.addAll(List.of("add", "remove", "pool", "list"));
		   case "gen" -> options.addAll(List.of("templates", "generate", "offers", "list", "install", "refresh"));
		   case "givers" -> options.addAll(List.of("here", "fill", "reset", "clear", "chests", "list"));
		   case "level", "lvl" -> {
			   options.addAll(List.of("set", "give", "zone"));
			   getServer().getOnlinePlayers().forEach(p -> options.add(p.getName()));
		   }
		   case "gear" -> options.addAll(List.of("level", "rarity", "set", "stone", "essence", "clear"));
		   default -> { }
		   }
	   } else if (args.length == 3) {
		   String action = args[1].toLowerCase();
		   if ((sub.equals("quest") || sub.equals("q")) && action.equals("edit")
				   || (sub.equals("npcquest") || sub.equals("nq")) && (action.equals("add") || action.equals("remove"))) {
			   options.addAll(questIds());
		   } else if ((sub.equals("quest") || sub.equals("q")) && action.equals("start")) {
			   getServer().getOnlinePlayers().forEach(p -> options.add(p.getName()));
		   } else if ((sub.equals("quest") || sub.equals("q")) && action.equals("reset")) {
			   for (OfflinePlayer p : Bukkit.getOfflinePlayers()) {
				   if (p.getName() != null) options.add(p.getName());
			   }
		   } else if ((sub.equals("level") || sub.equals("lvl")) && (action.equals("set") || action.equals("give"))) {
			   getServer().getOnlinePlayers().forEach(p -> options.add(p.getName()));
		   } else if (sub.equals("givers") && action.equals("fill")) {
			   options.add("max");
		   } else if (sub.equals("gen") && action.equals("generate")) {
			   options.addAll(generatedQuests.getTemplates().keySet());
		   }
	   } else if (args.length == 4 && (sub.equals("quest") || sub.equals("q"))
			   && (args[1].equalsIgnoreCase("start") || args[1].equalsIgnoreCase("reset"))) {
		   options.addAll(questIds());
	   }
	   return StringUtil.copyPartialMatches(args[args.length - 1], options, new ArrayList<>());
   }

   private List<String> questIds() {
	   List<String> ids = new ArrayList<>();
	   for (Quest quest : qr.getQuests()) {
		   ids.add(quest.getId());
	   }
	   return ids;
   }

   private List<String> loreNames() {
	   var section = df.getData().getConfigurationSection("lores");
	   return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
   }

   //Getters!
   public ChestHandler getChestHandler() { return ch; }
   public QuestMarkers getQuestMarkers() { return questMarkers; }
   public QuestWaypoints getQuestWaypoints() { return questWaypoints; }
   public Progression getProgression() { return progression; }
   public Levels getLevels() { return levels; }
   public io.github.willywonka125.SignolegisRPG.skills.Skills getSkills() { return skills; }
   public io.github.willywonka125.SignolegisRPG.progression.LevelRewards getLevelRewards() { return levelRewards; }
   public QuestItems getQuestItems() { return questItems; }
   public BossFights getBossFights() { return bossFights; }
   public MobGuards getMobGuards() { return mobGuards; }
   public KillEncounters getKillEncounters() { return killEncounters; }
   public Gear getGear() { return gear; }

   public io.github.willywonka125.SignolegisRPG.quests.DeliveryScreen getDeliveryScreen() { return deliveryScreen; }
   public io.github.willywonka125.SignolegisRPG.quests.PayScreen getPayScreen() { return payScreen; }
   public io.github.willywonka125.SignolegisRPG.progression.EnchantMenu getEnchantMenu() { return enchantMenu; }
   public io.github.willywonka125.SignolegisRPG.progression.GearUpgrades getGearUpgrades() { return gearUpgrades; }
   public io.github.willywonka125.SignolegisRPG.combat.GearListener getGearListener() { return gearListener; }
   public io.github.willywonka125.SignolegisRPG.combat.MobLevels getMobLevels() { return mobLevels; }
   public io.github.willywonka125.SignolegisRPG.combat.PlayerStats getPlayerStats() { return playerStats; }
   public WorldGen getWorldGen() { return worldGen; }
   public io.github.willywonka125.SignolegisRPG.progress.Collections getCollections() { return collections; }
   public io.github.willywonka125.SignolegisRPG.progress.Reputation getReputation() { return reputation; }
   public io.github.willywonka125.SignolegisRPG.progress.Story getStory() { return story; }
   public io.github.willywonka125.SignolegisRPG.progress.Parties getParties() { return parties; }
   public io.github.willywonka125.SignolegisRPG.progress.Dungeons getDungeons() { return dungeons; }
   public io.github.willywonka125.SignolegisRPG.progress.Elites getElites() { return elites; }
   public io.github.willywonka125.SignolegisRPG.progress.Accessories getAccessories() { return accessories; }
   public io.github.willywonka125.SignolegisRPG.progress.Perks getPerks() { return perks; }
   public io.github.willywonka125.SignolegisRPG.progress.Forge getForge() { return forge; }
   public io.github.willywonka125.SignolegisRPG.progress.Events getEvents() { return events; }
   public io.github.willywonka125.SignolegisRPG.progress.Bounties getBounties() { return bounties; }
   public io.github.willywonka125.SignolegisRPG.progress.BossKeys getBossKeys() { return bossKeys; }
   public io.github.willywonka125.SignolegisRPG.progress.Market getMarket() { return market; }
   public io.github.willywonka125.SignolegisRPG.core.ExploitGuards getExploitGuards() { return exploitGuards; }
   public io.github.willywonka125.SignolegisRPG.cities.Cities getCities() { return cities; }
   public io.github.willywonka125.SignolegisRPG.core.PlayerStore getPlayerStore() { return playerStore; }
   public QuestEditor getQuestEditor() { return questEditor; }
   public GenCommand getGenCommand() { return genCommand; }
   public DataFile getDataFile() { return df; }
   public LoreRegister getRegister() { return r; }
   public ChestRegister getChestRegister () { return cr; }
   public ChestStateFile getChestStateFile () { return csf; }
   public QuestRegister getQuestRegister () { return qr; }
   public QuestManager getQuestManager () { return qm; }
   public GeneratedQuests getGeneratedQuests () { return generatedQuests; }
   public AnchorGivers getAnchorGivers () { return anchorGivers; }
   /** @return Generated places (towns, dungeons...); never null, but may be a NoPlaces that knows nothing. */
   public Places getPlaces () { return places; }
   
}
