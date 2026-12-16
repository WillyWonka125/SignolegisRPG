package io.github.willywonka125.SignolegisRPG.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerStoreTest {

	private static final Logger LOG = Logger.getLogger("test");
	private final UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@TempDir
	Path dir;

	private PlayerStore open() throws Exception {
		return PlayerStore.open(dir.toFile(), LOG);
	}

	@Test
	void firstOpenImportsAndBacksUpTheYamlFiles() throws Exception {
		Files.createDirectories(dir.resolve("playerdata"));
		String quests = "level:\n  level: 12\n  xp: 345\n";
		Files.writeString(dir.resolve("playerdata/" + id + ".yml"), quests);
		Files.writeString(dir.resolve("skills.yml"), "players:\n  " + id + ":\n    mining:\n      level: 7\n      xp: 9\n");
		PlayerStore store = open();
		assertEquals(quests, store.get(PlayerStore.QUESTS, id));
		assertTrue(store.get(PlayerStore.SKILLS, id).contains("level: 7"));
		store.close();
		File[] backups = dir.resolve("backups").toFile().listFiles();
		assertEquals(1, backups.length);
		assertTrue(new File(backups[0], "playerdata/" + id + ".yml").exists());
		assertTrue(new File(backups[0], "skills.yml").exists());
	}

	@Test
	void savesSurviveAReopenAndKeepTheYamlCopy() throws Exception {
		PlayerStore store = open();
		assertNull(store.get(PlayerStore.QUESTS, id));
		store.saveQuests(id, "level:\n  level: 2\n");
		store.saveQuests(id, "level:\n  level: 3\n");
		store.saveSkills(Map.of(id, "mining:\n  level: 4\n"), "players: {}\n");
		store.close();
		assertEquals("level:\n  level: 3\n", Files.readString(dir.resolve("playerdata/" + id + ".yml")));
		assertEquals("players: {}\n", Files.readString(dir.resolve("skills.yml")));
		store = open();
		assertEquals("level:\n  level: 3\n", store.get(PlayerStore.QUESTS, id));
		assertEquals("mining:\n  level: 4\n", store.get(PlayerStore.SKILLS, id));
		store.close();
	}

	@Test
	void aFileChangedByAnOlderJarIsImportedAgain() throws Exception {
		PlayerStore store = open();
		store.saveQuests(id, "level:\n  level: 3\n");
		store.close();
		Path file = dir.resolve("playerdata/" + id + ".yml");
		Files.writeString(file, "level:\n  level: 9\n");
		Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 60_000));
		store = open();
		assertEquals("level:\n  level: 9\n", store.get(PlayerStore.QUESTS, id));
		store.close();
	}

	@Test
	void anUntouchedFileDoesNotOverwriteTheDatabase() throws Exception {
		PlayerStore store = open();
		store.saveQuests(id, "level:\n  level: 3\n");
		store.close();
		Path file = dir.resolve("playerdata/" + id + ".yml");
		Files.writeString(file, "level:\n  level: 1\n");
		Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() - 60_000));
		store = open();
		assertEquals("level:\n  level: 3\n", store.get(PlayerStore.QUESTS, id));
		store.close();
	}

	@Test
	void coinTotalsAddUpByReason() throws Exception {
		PlayerStore store = open();
		store.logCoins(id, "Will", 100, "Quest reward");
		store.logCoins(id, "Will", 50, "Quest reward");
		store.logCoins(id, "Will", -40, "Reforge");
		assertEquals(List.of(new PlayerStore.CoinTotal("Quest reward", 2, 150), new PlayerStore.CoinTotal("Reforge", 1, -40)),
				store.coinTotals(0));
		assertTrue(store.coinTotals(System.currentTimeMillis() + 60_000).isEmpty());
		assertTrue(store.healthy());
		store.close();
	}
}
