package io.github.willywonka125.SignolegisRPG;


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
import io.github.willywonka125.SignolegisRPG.util.PendingCommand;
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
import org.bukkit.entity.HumanEntity;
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
	private QuestItems questItems = null;
	private BossFights bossFights = null;
	private MobGuards mobGuards = null;
	private KillEncounters killEncounters = null;
	private FindSpots findSpots = null;
	private Gear gear = null;
	private LevelCommand levelCommand = null;
	private WorldGen worldGen = null;

	// Theme!
	ChatColor primaryColor = ChatColor.AQUA;
	ChatColor secondaryColor = ChatColor.GREEN;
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
		giversCommand = new GiversCommand(this);
		questListener = new QuestListener(this);
		questNPCListener = new QuestNPCListener(this);
		questNotifier = new QuestNotifier(this);
		questMarkers = new QuestMarkers(this);
		questWaypoints = new QuestWaypoints(this);
		progression = new Progression(this);
		levels = new Levels(this, progression);
		questItems = new QuestItems(this);
		mobGuards = new MobGuards(this);
		bossFights = new BossFights(this);
		killEncounters = new KillEncounters(this, mobGuards);
		findSpots = new FindSpots(this);
		gear = new Gear(this, progression);
		levelCommand = new LevelCommand(this);
		q = new Quests(this);
		gu = new GeneralUtil(this);
		ch = new ChestHandler(this);
		ml = new MenuListener(this);
		chestProtectionListener = new ChestProtectionListener(this);
		chestInteractionListener = new ChestInteractionListener(this);
		chestAccessListener = new ChestAccessListener(this);
	
		//Register Commands
		getCommand("quests").setExecutor(q);
		getCommand("quests").setTabCompleter(q);
		getCommand("signo").setTabCompleter(this);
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
		getServer().getPluginManager().registerEvents(questItems, this);
		getServer().getPluginManager().registerEvents(mobGuards, this);
		getServer().getPluginManager().registerEvents(bossFights, this);
		getServer().getPluginManager().registerEvents(killEncounters, this);
		getServer().getPluginManager().registerEvents(questEditor, this);
		getServer().getPluginManager().registerEvents(generatedQuests, this);
		getServer().getPluginManager().registerEvents(anchorGivers, this);
	   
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
	   bossFights.start();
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
	   if (qm != null) qm.shutdown();
	   if (questMarkers != null) questMarkers.removeAll();
	   if (questEditor != null) questEditor.saveDrafts(); // unsaved editor drafts survive the restart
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
		   primaryColor + "/sg h,help,?" + secondaryColor + " - Display this help menu.",
		   primaryColor + "/sg ll,listlores" + secondaryColor + " - List all registered lore books.",
		   primaryColor + "/sg rl,registerlore <name>" + secondaryColor +" - Register a lore book with [name].",
		   primaryColor + "/sg gl,getlore <name>" + secondaryColor + " - Retrieves a registered lore.",
		   primaryColor + "/sg dl,deletelore <name>" + secondaryColor + " - Deletes a registered lore.",
		   primaryColor + "/sg rc,registerchest <chestname>" + secondaryColor +" - Register the chest you are looking at.",
		   primaryColor + "/sg dc,deletechest [name]" + secondaryColor + " - Delete (unregister) the chest you are looking at, or chest [name].",
		   primaryColor + "/sg lc,listchests" + secondaryColor + " - List all registered chests.",
		   primaryColor + "/sg ce,chesteditor" + secondaryColor + " - Opens the chest edit menu for the chest you're looking at.",
		   primaryColor + "/sg rr,resetrefills" + secondaryColor + " - Restart the refills (counts, timers, schedule) of the chest you're looking at.",
		   primaryColor + "/sg q,quest" + secondaryColor + " - Quest admin: edit, reload, list, here, start, reset.",
		   primaryColor + "/sg nq,npcquest" + secondaryColor + " - Quests offered by the selected NPC: add, remove, pool, list.",
		   primaryColor + "/sg gen" + secondaryColor + " - Generated quests: templates, generate, offers, list, refresh.",
		   primaryColor + "/sg givers" + secondaryColor + " - Quest givers at generated towns/sites: here, fill, reset, clear, list.",
		   primaryColor + "/sg level [player]" + secondaryColor + " - Level, XP, power and zone. Also: set, give, zone.",
		   primaryColor + "/sg gear [level <n>|clear]" + secondaryColor + " - Gear level of the item in your hand.",
		   primaryColor + "/sg fb,feedback <text>" + secondaryColor + " - Write a note to feedback.txt in the plugin folder (with time and position).",
		   primaryColor + "/sg reload" + secondaryColor + " - Reload config.yml, data.yml (chests, lores), chest_state.yml, the quests and worldgen.yml.",
		   primaryColor + "/swg" + secondaryColor + " - World generator: tp, find, here, locate, dungeon, volcano, randomtp, mapexport, reload."
   };
   
   
   @Override
   public boolean onCommand(CommandSender sender, Command cmd, String commandlabel, String[] args) {
       if (!(sender instanceof Player player)) {
           sender.sendMessage("The Signolegis plugin can only be used by players.");
           return true;
       }

       // Empty args, "help", "?" and unknown subcommands all fall through to default
       String sub = args.length > 0 ? args[0].toLowerCase() : "";

       switch (sub) {
           case "registerlore", "rl" -> {
               if (args.length < 2) {
                   player.sendMessage(ChatColor.RED + "You must specify a name!");
                   return true;
               }
               ItemStack book = player.getInventory().getItemInMainHand();
               if (book.getType() != Material.WRITTEN_BOOK) {
                   player.sendMessage(ChatColor.RED + "The item in your hand is not a book!");
                   return true;
               }
               r.registerLore(getArgs(args, 1), book, player); // Supports names with spaces
           }

           case "listlores", "ll" -> player.sendMessage(r.listLores());

           case "getlore", "gl" -> {
               if (args.length < 2) {
                   player.sendMessage(ChatColor.RED + "You must specify a name! (Names can have spaces :D)");
                   return true;
               }
               String loreName = getArgs(args, 1);
               if (!r.isLoreRegistered(loreName)) {
                   player.sendMessage(ChatColor.RED + "No lore registered with that name.");
                   return true;
               }
               player.getInventory().addItem(r.getLore(loreName));
               player.sendMessage(ChatColor.GREEN + "Given lore " + loreName);
           }
           
           // Utilizes PendingCommand
           case "deletelore", "dl" -> {
    		   if (args.length < 2) {
                   player.sendMessage(ChatColor.RED + "You must specify a name! (Names can have spaces :D)");
                   return true;
               }
    		   
    		   String loreName = getArgs(args, 1);
    		   if (!r.isLoreRegistered(loreName)) {
    			   player.sendMessage(ChatColor.RED + "No lore registered with that name.");
                   return true;
    		   }

    		   Runnable action = () -> {
    			   player.sendMessage(r.deleteLore(loreName));
    		   };
    		   PendingCommand pcmd = pendingCommands.put(player.getUniqueId(), 
    				   new PendingCommand(player.getUniqueId(), System.currentTimeMillis(), action, "delete lore " + loreName));
    		   if (pcmd != null) {
    			   player.sendMessage(primaryColor + "Previous action " + secondaryColor + pcmd.getDescription() + primaryColor + " was replaced.");
    		   }
    		   player.sendMessage(ChatColor.RED + "You are about to delete a lore. This cannot be undone.");
    		   player.sendMessage(ChatColor.RED + "To confirm, run /sg confirm.");
    		   return true;
           }

           case "registerchest", "rc" -> {
               if (args.length < 2) {
                   player.sendMessage(ChatColor.RED + "More arguments needed. Usage: /sg rc <chestname with spaces>");
                   return true;
               }
               Block target = player.getTargetBlock(null, 100);
               player.sendMessage(cr.registerChest(target, getArgs(args, 1)));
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
        			   player.sendMessage(ChatColor.RED + "There are no chests registered with name " + name + ".");
        			   return true;
        		   } else if (keys.size() > 1) {
        			   String string = ChatColor.RED + "There are multiple chests registered with name " + name + ":\n";
        			   string += String.join("; ", keys);
        			   player.sendMessage(string);
        			   player.sendMessage(ChatColor.RED + "Look at the chest you want to delete, and run /sg dc");
        			   return true;
        		   } else {
        			   action = () -> {
        				   player.sendMessage(cr.deleteChest(name));
        			   };
        			   description = "delete chest "+ name + " at " + keys.get(0);
        		   }
        	   } else {
        		   //No name given, instead try to delete chest player is looking at.
        		   Block target = player.getTargetBlock(null, 100);
        		   if (target.getType() != Material.CHEST && target.getType() != Material.TRAPPED_CHEST) {
        			   player.sendMessage(ChatColor.RED + "You are not looking at a chest.");
        			   return true;
        		   }
        		   if (!cr.isChestRegistered(target)) {
        			   player.sendMessage(ChatColor.RED + "This chest is not registered.");
        			   return true;
        		   }
        		   // When we get to this point, we know the chest is registered.
        		   String registeredChestName = cr.getChestName(target);
        		   action = () -> {
        			   player.sendMessage(cr.deleteChest(target));
        		   };
        		   description = "delete chest " + registeredChestName;
        	   }
    		   PendingCommand pcmd = pendingCommands.put(player.getUniqueId(), 
    				   new PendingCommand(player.getUniqueId(), System.currentTimeMillis(), action, description));
    		   if (pcmd != null) {
    			   player.sendMessage(primaryColor + "Previous action " + secondaryColor + pcmd.getDescription() + primaryColor + " was replaced.");
    		   }
    		   player.sendMessage(ChatColor.RED + "You are about to delete a chest. This cannot be undone.");
    		   player.sendMessage(ChatColor.RED + "To confirm, run /sg confirm.");
    		   return true;

           }
           
           case "listchests", "lc" -> {
        	   player.sendMessage(cr.listChests());
           }
           
           case "chesteditor", "ce" -> {
        	   Block target = player.getTargetBlock(null, 100);
    		   if (target.getType() != Material.CHEST && target.getType() != Material.TRAPPED_CHEST) {
    			   player.sendMessage(ChatColor.RED + "You are not looking at a chest.");
    			   return true;
    		   }
    		   String key = cr.findRegisteredKey(target);
    		   if (key == null) { 
    			   player.sendMessage(ChatColor.RED + "This chest is not registered."); 
    			   return true;
    			   }
    		   ChestEditorHolder editMenu = new ChestEditorHolder(this, cr.getChest(key));
    		   player.openInventory(editMenu.getInventory());
           }
           
           case "resetrefills", "rr" -> {
        	   Block target = player.getTargetBlock(null, 100);
        	   String key = cr.findRegisteredKey(target);
        	   if (key == null) {
        		   player.sendMessage(ChatColor.RED + "You are not looking at a registered chest.");
        		   return true;
        	   }
        	   int owners = csf.resetRefills(key);
        	   player.sendMessage(ChatColor.GREEN + "Restarted the refills of '" + cr.getChest(key).getName() + "' for "
        			   + owners + " owner(s). Stored contents were kept.");
           }

           case "feedback", "fb" -> {
        	   String text = getArgs(args, 1);
        	   if (text.isEmpty()) {
        		   player.sendMessage(ChatColor.RED + "Usage: /sg feedback <what you noticed>");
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
        		   player.sendMessage(ChatColor.GREEN + "Feedback saved to feedback.txt.");
        	   } catch (java.io.IOException ex) {
        		   getLogger().log(Level.WARNING, "Could not write feedback.txt", ex);
        		   player.sendMessage(ChatColor.RED + "Could not save the feedback; see the console.");
        	   }
           }

           case "quest", "q" -> questAdmin.handleQuest(player, args);

           case "npcquest", "nq" -> questAdmin.handleNpcQuest(player, args);

           case "gen" -> genCommand.handle(player, args);
           case "givers" -> giversCommand.handle(player, args);
           case "level", "lvl" -> levelCommand.handleLevel(player, args);
           case "gear" -> levelCommand.handleGear(player, args);

           case "confirm" -> {
        	   
        	   //Get the PendingCommand and remove it in one line!.
       	    	PendingCommand pcmd = pendingCommands.remove(player.getUniqueId());
        	   
        	   //Check if a PendingCommand can be found for the player's UUID
        	   if (pcmd == null) {
        		   player.sendMessage(ChatColor.DARK_RED + "You have no pending commands.");
        		   return true;
        	   }
   
        	   //Check timestamp first
        	   if (System.currentTimeMillis() - pcmd.getTimestamp() > CONFIRM_TIMEOUT_MS) {
        		   player.sendMessage(ChatColor.DARK_RED + "Command expired. Please try again.");
        		   return true;
        	   }
        	   
        	   player.sendMessage(primaryColor + "Confirmed: " + secondaryColor + pcmd.getDescription());
        	   pcmd.getCommand().run();
        	   return true;
           }
           
           case "reload" -> {
        	   // Close per-player/per-group chests first (saving them), so nothing open goes stale.
        	   for (RegisteredChest chest : cr.getChests()) {
        		   ch.closeVirtual(chest.getKey());
        	   }
        	   reloadConfig();
        	   df.reloadDataFile();
        	   csf.reload();
        	   cr.loadAll();
        	   player.sendMessage(ChatColor.GREEN + "Reloaded config.yml, data.yml and chest_state.yml ("
        			   + cr.getChests().size() + " chests).");
        	   questAdmin.handleQuest(player, new String[] { "quest", "reload" });
        	   worldGen.reloadGenConfig();
        	   player.sendMessage(ChatColor.GREEN + "Reloaded worldgen.yml (only affects newly generated chunks).");
        	   player.sendMessage(ChatColor.GRAY + "The swg settings (swg.enabled, swg.worlds) need a server restart.");
           }

           default -> player.sendMessage(help); // Future support for multiple pages
       }

       return true;
   }
   
   /**
    * Queues an action that runs when the player types /sg confirm (for actions outside onCommand, e.g. menus).
    * Replaces any action the player already had queued.
    * @param player The player who must confirm.
    * @param action What to do on confirm.
    * @param description Short description, shown on confirm (e.g. "switch chest X to SHARED").
    * @param warning Warning shown now, before the "To confirm" line.
    */
   public void queueConfirm(HumanEntity player, Runnable action, String description, String warning) {
	   PendingCommand pcmd = pendingCommands.put(player.getUniqueId(),
			   new PendingCommand(player.getUniqueId(), System.currentTimeMillis(), action, description));
	   if (pcmd != null) {
		   player.sendMessage(primaryColor + "Previous action " + secondaryColor + pcmd.getDescription() + primaryColor + " was replaced.");
	   }
	   player.sendMessage(ChatColor.RED + warning);
	   player.sendMessage(ChatColor.RED + "To confirm, run /sg confirm.");
   }

   // -- Tab completion -----------------------------

   private static final List<String> SUBCOMMANDS = List.of("help", "listlores", "registerlore", "getlore", "deletelore",
		   "registerchest", "deletechest", "listchests", "chesteditor", "resetrefills", "quest", "npcquest", "gen",
		   "givers", "level", "gear", "feedback", "reload", "confirm");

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
		   case "quest", "q" -> options.addAll(List.of("edit", "reload", "list", "here", "start", "reset"));
		   case "npcquest", "nq" -> options.addAll(List.of("add", "remove", "pool", "list"));
		   case "gen" -> options.addAll(List.of("templates", "generate", "offers", "list", "install", "refresh"));
		   case "givers" -> options.addAll(List.of("here", "fill", "reset", "clear", "list"));
		   case "level", "lvl" -> {
			   options.addAll(List.of("set", "give", "zone"));
			   getServer().getOnlinePlayers().forEach(p -> options.add(p.getName()));
		   }
		   case "gear" -> options.addAll(List.of("level", "clear"));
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
   public QuestItems getQuestItems() { return questItems; }
   public BossFights getBossFights() { return bossFights; }
   public MobGuards getMobGuards() { return mobGuards; }
   public KillEncounters getKillEncounters() { return killEncounters; }
   public Gear getGear() { return gear; }
   public WorldGen getWorldGen() { return worldGen; }
   public QuestEditor getQuestEditor() { return questEditor; }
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
