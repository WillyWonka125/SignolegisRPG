package io.github.willywonka125.SignolegisRPG.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Player data (levels, quest progress, skills) in a SQLite database: plugins/SignolegisRPG/signolegis.db.
 * <p>
 * A player's row is read the first time it's asked for and kept in memory after that. Writes go to one
 * background thread, which updates the database and then the old YAML file as a readable copy. That copy is
 * what makes going back to an older jar safe; if the older jar changes it, the newer file is imported again
 * the next time this opens.
 */
public final class PlayerStore {

	public static final String QUESTS = "quests";
	public static final String SKILLS = "skills";
	/** Discovered waystones. Database only: no older version has a file for these. */
	public static final String TRAVEL = "travel";
	/** Taken and finished contracts. Database only. */
	public static final String CONTRACTS = "contracts";

	public static final String COLLECTIONS = "collections";
	public static final String REPUTATION = "reputation";
	public static final String STORY = "story_v2";

	public static final String DUNGEONS = "dungeons";

	public static final String ACCESSORIES = "accessories";
	public static final String PERKS = "perks";

	public static final String BOUNTIES = "bounties";

	/** A YAML file newer than our last write by more than this was changed by something else. */
	private static final long CHANGED_MARGIN_MS = 5_000;

	private final File folder;
	private final Logger log;
	private final Connection db;
	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> new Thread(r, "SignolegisRPG-database"));
	private final Map<String, Map<UUID, String>> sections = new ConcurrentHashMap<>();
	/** Section + player pairs already looked up and found empty. */
	private final Set<String> absent = ConcurrentHashMap.newKeySet();
	/** A second connection for reads, so they don't wait behind the writer. */
	private Connection reads;
	/** Rows whose last write failed. Tried again before the next write and at shutdown. Worker thread only. */
	private final Map<List<String>, String> failed = new java.util.LinkedHashMap<>();

	private PlayerStore(File folder, Logger log, Connection db) {
		this.folder = folder;
		this.log = log;
		this.db = db;
		sections.put(QUESTS, new ConcurrentHashMap<>());
		sections.put(SKILLS, new ConcurrentHashMap<>());
		sections.put(TRAVEL, new ConcurrentHashMap<>());
		sections.put(CONTRACTS, new ConcurrentHashMap<>());
		sections.put(COLLECTIONS, new ConcurrentHashMap<>());
		sections.put(REPUTATION, new ConcurrentHashMap<>());
		sections.put(STORY, new ConcurrentHashMap<>());
		sections.put(DUNGEONS, new ConcurrentHashMap<>());
		sections.put(ACCESSORIES, new ConcurrentHashMap<>());
		sections.put(PERKS, new ConcurrentHashMap<>());
		sections.put(BOUNTIES, new ConcurrentHashMap<>());
	}

	/**
	 * Opens (and on first use fills) the database in this plugin data folder.
	 * @throws Exception if it can't be used; the caller should carry on with the YAML files.
	 */
	public static PlayerStore open(File folder, Logger log) throws Exception {
		Class.forName("org.sqlite.JDBC");
		folder.mkdirs();
		Connection c = DriverManager.getConnection("jdbc:sqlite:" + new File(folder, "signolegis.db").getAbsolutePath());
		PlayerStore store = new PlayerStore(folder, log, c);
		try {
			store.init();
		} catch (Exception ex) {
			store.worker.shutdown();
			c.close();
			throw ex;
		}
		return store;
	}

	private void init() throws SQLException, IOException {
		try (Statement s = db.createStatement()) {
			s.execute("PRAGMA journal_mode=WAL");
			s.execute("PRAGMA busy_timeout=5000");
			s.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
			s.execute("CREATE TABLE IF NOT EXISTS player_data (uuid TEXT NOT NULL, section TEXT NOT NULL, data TEXT NOT NULL,"
					+ " PRIMARY KEY (uuid, section))");
			s.execute("CREATE TABLE IF NOT EXISTS coin_log (at INTEGER NOT NULL, uuid TEXT NOT NULL, name TEXT NOT NULL,"
					+ " amount REAL NOT NULL, reason TEXT NOT NULL)");
			// The coin report never looks further back than this.
			s.execute("DELETE FROM coin_log WHERE at < " + (System.currentTimeMillis() - 90L * 86_400_000));
		}
		reads = DriverManager.getConnection("jdbc:sqlite:" + new File(folder, "signolegis.db").getAbsolutePath());
		String last = meta("last_write");
		if (last == null) {
			backupYaml();
			importYaml(Long.MIN_VALUE);
		} else {
			importYaml(Long.parseLong(last) + CHANGED_MARGIN_MS);
		}
	}

	private String meta(String key) throws SQLException {
		try (PreparedStatement p = db.prepareStatement("SELECT value FROM meta WHERE key = ?")) {
			p.setString(1, key);
			try (ResultSet rs = p.executeQuery()) {
				return rs.next() ? rs.getString(1) : null;
			}
		}
	}

	private void touch() throws SQLException {
		try (PreparedStatement p = db.prepareStatement("INSERT OR REPLACE INTO meta (key, value) VALUES ('last_write', ?)")) {
			p.setString(1, Long.toString(System.currentTimeMillis()));
			p.executeUpdate();
		}
	}

	/** Copies the YAML player data aside, untouched, before the first import. */
	private void backupYaml() throws IOException {
		File playerdata = new File(folder, "playerdata");
		File skills = new File(folder, "skills.yml");
		File[] files = playerdata.listFiles((d, n) -> n.endsWith(".yml"));
		if ((files == null || files.length == 0) && !skills.exists()) {
			return;
		}
		Path to = folder.toPath().resolve("backups")
				.resolve("before-database-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
		Files.createDirectories(to.resolve("playerdata"));
		if (files != null) {
			for (File f : files) {
				Files.copy(f.toPath(), to.resolve("playerdata").resolve(f.getName()));
			}
		}
		if (skills.exists()) {
			Files.copy(skills.toPath(), to.resolve("skills.yml"));
		}
		log.info("Player data copied to " + to + " before moving it into the database.");
	}

	/** Imports, in one transaction, every YAML file modified after the given time. */
	private void importYaml(long newerThan) throws SQLException, IOException {
		int quests = 0;
		int skills = 0;
		db.setAutoCommit(false);
		try {
			File[] files = new File(folder, "playerdata").listFiles((d, n) -> n.endsWith(".yml"));
			if (files != null) {
				for (File f : files) {
					if (f.lastModified() <= newerThan) {
						continue;
					}
					UUID id = parse(f.getName().substring(0, f.getName().length() - 4));
					if (id == null) {
						continue;
					}
					String text = Files.readString(f.toPath(), StandardCharsets.UTF_8);
					if (!valid(text, f)) {
						continue;
					}
					upsert(id, QUESTS, text);
					sections.get(QUESTS).put(id, text);
					quests++;
				}
			}
			File skillsFile = new File(folder, "skills.yml");
			if (skillsFile.exists() && skillsFile.lastModified() > newerThan) {
				YamlConfiguration yml = YamlConfiguration.loadConfiguration(skillsFile);
				ConfigurationSection players = yml.getConfigurationSection("players");
				if (players != null) {
					for (String key : players.getKeys(false)) {
						UUID id = parse(key);
						ConfigurationSection from = players.getConfigurationSection(key);
						if (id == null || from == null) {
							continue;
						}
						YamlConfiguration row = new YamlConfiguration();
						from.getValues(true).forEach((k, v) -> {
							if (!(v instanceof ConfigurationSection)) {
								row.set(k, v);
							}
						});
						String text = row.saveToString();
						upsert(id, SKILLS, text);
						sections.get(SKILLS).put(id, text);
						skills++;
					}
				}
			}
			touch();
			db.commit();
		} catch (SQLException | IOException | RuntimeException ex) {
			db.rollback();
			throw ex;
		} finally {
			db.setAutoCommit(true);
		}
		if (quests + skills > 0) {
			log.info("Imported into the database: quest/level data for " + quests + " player(s), skills for " + skills + ".");
		}
	}

	private boolean valid(String text, File f) {
		try {
			new YamlConfiguration().loadFromString(text);
			return true;
		} catch (InvalidConfigurationException ex) {
			log.log(Level.SEVERE, "Skipping " + f + ": it isn't valid YAML.", ex);
			return false;
		}
	}

	private static UUID parse(String s) {
		try {
			return UUID.fromString(s);
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private void upsert(UUID id, String section, String text) throws SQLException {
		try (PreparedStatement p = db.prepareStatement("INSERT OR REPLACE INTO player_data (uuid, section, data) VALUES (?, ?, ?)")) {
			p.setString(1, id.toString());
			p.setString(2, section);
			p.setString(3, text);
			p.executeUpdate();
		}
	}

	/** @return The saved YAML text, or null if this player has none. */
	public String get(String section, UUID id) {
		Map<UUID, String> rows = sections.get(section);
		String text = rows.get(id);
		if (text != null || absent.contains(section + id)) {
			return text;
		}
		synchronized (reads) {
			try (PreparedStatement p = reads.prepareStatement("SELECT data FROM player_data WHERE uuid = ? AND section = ?")) {
				p.setString(1, id.toString());
				p.setString(2, section);
				try (ResultSet rs = p.executeQuery()) {
					if (rs.next()) {
						rows.putIfAbsent(id, rs.getString(1));
					} else {
						absent.add(section + id);
					}
				}
			} catch (SQLException ex) {
				throw new IllegalStateException("Could not read " + section + " data for " + id, ex);
			}
		}
		return rows.get(id);
	}

	/** @return Every player with data in this section. */
	public Set<UUID> players(String section) {
		Set<UUID> out = new java.util.HashSet<>(sections.get(section).keySet());
		synchronized (reads) {
			try (PreparedStatement p = reads.prepareStatement("SELECT uuid FROM player_data WHERE section = ?")) {
				p.setString(1, section);
				try (ResultSet rs = p.executeQuery()) {
					while (rs.next()) {
						out.add(UUID.fromString(rs.getString(1)));
					}
				}
			} catch (SQLException ex) {
				throw new IllegalStateException("Could not list " + section + " data", ex);
			}
		}
		return out;
	}

	/** Writes one row, or remembers it for another try. Worker thread only. @return false if it failed. */
	private boolean put(UUID id, String section, String text) {
		retryFailed();
		List<String> row = List.of(id.toString(), section);
		try {
			upsert(id, section, text);
			failed.remove(row);
			return true;
		} catch (SQLException ex) {
			failed.put(row, text);
			log.log(Level.SEVERE, "Could not save " + section + " data for " + id + ". It will be tried again.", ex);
			return false;
		}
	}

	private void retryFailed() {
		if (failed.isEmpty()) {
			return;
		}
		failed.entrySet().removeIf(e -> {
			try {
				upsert(UUID.fromString(e.getKey().get(0)), e.getKey().get(1), e.getValue());
				return true;
			} catch (SQLException ex) {
				return false;
			}
		});
	}

	/** Saves one player's quest/level data, and its YAML copy. */
	public void saveQuests(UUID id, String text) {
		sections.get(QUESTS).put(id, text);
		worker.execute(() -> {
			boolean saved = put(id, QUESTS, text);
			try {
				writeFile(new File(new File(folder, "playerdata"), id + ".yml"), text);
				if (saved && failed.isEmpty()) {
					touch(); // left alone after a failure, so the newer YAML copy is imported on the next start
				}
			} catch (SQLException | IOException ex) {
				log.log(Level.SEVERE, "Could not save quest progress for " + id, ex);
			}
		});
	}

	/**
	 * Saves the changed players' skills in one transaction, and the YAML copy of all skills.
	 * @param changed Each changed player's YAML text.
	 * @param wholeFile The full text of skills.yml.
	 */
	public void saveSkills(Map<UUID, String> changed, String wholeFile) {
		Map<UUID, String> copy = Map.copyOf(changed);
		sections.get(SKILLS).putAll(copy);
		worker.execute(() -> {
			boolean saved = true;
			for (Map.Entry<UUID, String> e : copy.entrySet()) {
				saved &= put(e.getKey(), SKILLS, e.getValue());
			}
			try {
				writeFile(new File(folder, "skills.yml"), wholeFile);
				if (saved && failed.isEmpty()) {
					touch();
				}
			} catch (SQLException | IOException ex) {
				log.log(Level.SEVERE, "Could not save skills", ex);
			}
		});
	}

	/** Saves one player's data in a section that has no YAML copy. */
	public void save(String section, UUID id, String text) {
		sections.get(section).put(id, text);
		worker.execute(() -> put(id, section, text));
	}

	private static void writeFile(File file, String text) throws IOException {
		Path target = file.toPath();
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(file.getName() + ".tmp");
		Files.writeString(tmp, text, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException ex) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Records coins given (positive) or taken (negative). */
	public void logCoins(UUID id, String name, double amount, String reason) {
		long at = System.currentTimeMillis();
		worker.execute(() -> {
			try (PreparedStatement p = db.prepareStatement("INSERT INTO coin_log (at, uuid, name, amount, reason) VALUES (?, ?, ?, ?, ?)")) {
				p.setLong(1, at);
				p.setString(2, id.toString());
				p.setString(3, name);
				p.setDouble(4, amount);
				p.setString(5, reason);
				p.executeUpdate();
			} catch (SQLException ex) {
				log.log(Level.WARNING, "Could not write to the coin log", ex);
			}
		});
	}

	/** One line of the coin report: how often a reason came up, and the coins it moved. */
	public record CoinTotal(String reason, int times, double amount) { }

	/** @return Coin totals by reason since the given time. Waits for queued writes; call off the main thread. */
	public List<CoinTotal> coinTotals(long since) throws InterruptedException, ExecutionException {
		return worker.submit(() -> {
			List<CoinTotal> out = new ArrayList<>();
			try (PreparedStatement p = db.prepareStatement(
					"SELECT reason, COUNT(*), SUM(amount) FROM coin_log WHERE at >= ? GROUP BY reason ORDER BY SUM(amount) DESC")) {
				p.setLong(1, since);
				try (ResultSet rs = p.executeQuery()) {
					while (rs.next()) {
						out.add(new CoinTotal(rs.getString(1), rs.getInt(2), rs.getDouble(3)));
					}
				}
			}
			return out;
		}).get();
	}

	/** @return true if the database answers. Used by the self-test. */
	public boolean healthy() {
		try {
			return worker.submit(() -> {
				// A plain read: a full integrity check gets slower as the database grows.
				try (Statement s = db.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM meta")) {
					return rs.next() && failed.isEmpty();
				}
			}).get(5, TimeUnit.SECONDS);
		} catch (Exception ex) {
			return false;
		}
	}

	/** Finishes the queued writes and closes the database. */
	public void close() {
		worker.execute(this::retryFailed);
		worker.shutdown();
		try {
			if (!worker.awaitTermination(30, TimeUnit.SECONDS)) {
				log.severe("The database didn't finish saving within 30 seconds.");
			}
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
		try {
			reads.close();
			db.close();
		} catch (SQLException ex) {
			log.log(Level.WARNING, "Could not close the database", ex);
		}
	}
}
