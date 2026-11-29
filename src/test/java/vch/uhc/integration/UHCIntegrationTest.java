package vch.uhc.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Arrow;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import vch.uhc.UHC;
import vch.uhc.managers.ui.UHCMenuHolder;
import vch.uhc.misc.BaseItem;
import vch.uhc.misc.Settings;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.UHCPlayer;

/**
 * End-to-end tests: each test boots a simulated Paper server (MockBukkit),
 * loads the plugin and drives real game situations through events and ticks.
 */
@DisplayName("UHC integration (simulated server)")
class UHCIntegrationTest {

    private static final int TICKS_PER_SECOND = 20;

    private ServerMock server;
    private WorldMock world;
    private UHC plugin;
    private Settings settings;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("world");
        plugin = MockBukkit.load(UHC.class);
        settings = plugin.getSettings();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private UHCPlayer uhc(PlayerMock player) {
        return plugin.getPlayerManager().getPlayerByUUID(player.getUniqueId());
    }

    private void runSeconds(int seconds) {
        server.getScheduler().performTicks((long) seconds * TICKS_PER_SECOND);
    }

    private void setAgreement(int minutes) {
        settings.setAgreementHours(0);
        settings.setAgreementMinutes(minutes);
        settings.setAgreementSeconds(0);
    }

    @Nested
    @DisplayName("Game lifecycle")
    class Lifecycle {

        @Test
        @DisplayName("Plugin enables with no game running")
        void pluginEnables() {
            assertThat(plugin.isEnabled()).isTrue();
            assertThat(settings.getGameState()).isEqualTo(GameState.NONE);
        }

        @Test
        @DisplayName("Start prepares every participant")
        void startPreparesPlayers() {
            settings.setPlayerLives(3);
            PlayerMock p1 = server.addPlayer("Alice");
            PlayerMock p2 = server.addPlayer("Bob");
            p1.setGameMode(GameMode.SPECTATOR);

            assertThat(plugin.getUHCManager().start()).isTrue();

            assertThat(settings.getGameState()).isEqualTo(GameState.IN_PROGRESS);
            for (PlayerMock p : new PlayerMock[]{p1, p2}) {
                assertThat(uhc(p).getLives()).isEqualTo(3);
                assertThat(uhc(p).isIronman()).isTrue();
                assertThat(p.getGameMode()).isEqualTo(GameMode.SURVIVAL);
                assertThat(p.getInventory().contains(Material.OAK_BOAT)).isTrue();
            }
        }

        @Test
        @DisplayName("A second start is rejected while a game is running")
        void doubleStartRejected() {
            server.addPlayer();
            assertThat(plugin.getUHCManager().start()).isTrue();
            assertThat(plugin.getUHCManager().start()).isFalse();
        }

        @Test
        @DisplayName("Pause freezes the game clock and resume continues it")
        void pauseAndResume() {
            server.addPlayer();
            plugin.getUHCManager().start();
            runSeconds(3);
            int beforePause = plugin.getGameTimerManager().getTotalElapsedSeconds();
            assertThat(beforePause).isBetween(2, 3);

            assertThat(plugin.getUHCManager().pause()).isTrue();
            runSeconds(5);
            assertThat(plugin.getGameTimerManager().getTotalElapsedSeconds()).isEqualTo(beforePause);

            assertThat(plugin.getUHCManager().resume()).isTrue();
            runSeconds(2);
            assertThat(plugin.getGameTimerManager().getTotalElapsedSeconds()).isGreaterThan(beforePause);
        }

        @Test
        @DisplayName("A new game starts from a clean state")
        void secondGameIsReset() {
            setAgreement(10);
            server.addPlayer();
            plugin.getUHCManager().start();
            runSeconds(4);
            plugin.getUHCManager().cancel();

            plugin.getUHCManager().start();

            assertThat(plugin.getGameTimerManager().getTotalElapsedSeconds()).isZero();
            assertThat(plugin.getGameTimerManager().isAgreementActive()).isTrue();
            assertThat(plugin.getGameTimerManager().isBuffsApplied()).isFalse();
        }

        @Test
        @DisplayName("Last player alive wins and the game ends")
        void lastPlayerAliveWins() {
            PlayerMock p1 = server.addPlayer("Alice");
            PlayerMock p2 = server.addPlayer("Bob");
            plugin.getUHCManager().start();

            uhc(p2).setLives(0);
            runSeconds(6);

            assertThat(settings.getGameState()).isEqualTo(GameState.ENDED);
            assertThat(plugin.getUHCManager().getGameStats().getWinner()).isEqualTo(p1.getName());
        }

        @Test
        @DisplayName("A player joining mid-game is a spectator and does not block the win")
        void midGameJoinerIsSpectator() {
            PlayerMock p1 = server.addPlayer("Alice");
            PlayerMock p2 = server.addPlayer("Bob");
            plugin.getUHCManager().start();

            PlayerMock late = server.addPlayer("Late");
            assertThat(uhc(late).isAlive()).isFalse();
            assertThat(late.getGameMode()).isEqualTo(GameMode.SPECTATOR);

            uhc(p2).setLives(0);
            runSeconds(6);
            assertThat(settings.getGameState()).isEqualTo(GameState.ENDED);
            assertThat(p1.isOnline()).isTrue();
        }
    }

    @Nested
    @DisplayName("Combat")
    class Combat {

        @Test
        @DisplayName("Melee damage is blocked during the agreement")
        void meleeBlockedDuringAgreement() {
            setAgreement(10);
            PlayerMock attacker = server.addPlayer("Attacker");
            PlayerMock victim = server.addPlayer("Victim");
            plugin.getUHCManager().start();

            double before = victim.getHealth();
            victim.simulateDamage(4, attacker);

            assertThat(victim.getHealth()).isEqualTo(before);
        }

        @Test
        @DisplayName("Arrows are blocked during the agreement")
        void arrowsBlockedDuringAgreement() {
            setAgreement(10);
            PlayerMock attacker = server.addPlayer("Attacker");
            PlayerMock victim = server.addPlayer("Victim");
            plugin.getUHCManager().start();

            Arrow arrow = world.spawn(victim.getLocation(), Arrow.class);
            arrow.setShooter(attacker);
            double before = victim.getHealth();
            victim.simulateDamage(4, arrow);

            assertThat(victim.getHealth()).isEqualTo(before);
        }

        @Test
        @DisplayName("PvP works once there is no agreement")
        void pvpAllowedWithoutAgreement() {
            setAgreement(0);
            PlayerMock attacker = server.addPlayer("Attacker");
            PlayerMock victim = server.addPlayer("Victim");
            plugin.getUHCManager().start();
            runSeconds(1);

            double before = victim.getHealth();
            victim.simulateDamage(4, attacker);

            assertThat(victim.getHealth()).isLessThan(before);
        }

        @Test
        @DisplayName("Taking damage removes Ironman only from the damaged player")
        void ironmanLostOnDamage() {
            setAgreement(0);
            PlayerMock hurt = server.addPlayer("Hurt");
            PlayerMock safe = server.addPlayer("Safe");
            plugin.getUHCManager().start();

            hurt.simulateDamage(2, (org.bukkit.entity.Entity) null);

            assertThat(uhc(hurt).isIronman()).isFalse();
            assertThat(uhc(safe).isIronman()).isTrue();
        }
    }

    @Nested
    @DisplayName("Death")
    class Death {

        @Test
        @DisplayName("No item is lost when a full inventory dies")
        void deathChestKeepsEveryItem() {
            settings.setPlayerLives(2);
            PlayerMock player = server.addPlayer("Rich");
            server.addPlayer("Other");
            plugin.getUHCManager().start();

            player.getInventory().clear();
            for (int i = 0; i < 36; i++) {
                player.getInventory().setItem(i, new ItemStack(Material.DIRT, 64));
            }
            Location deathLoc = player.getLocation().clone();

            player.setHealth(0);

            long inChests = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy <= 1; dy++) {
                        var block = deathLoc.clone().add(dx, dy, dz).getBlock();
                        if (block.getState() instanceof org.bukkit.block.Chest chest) {
                            for (ItemStack item : chest.getBlockInventory().getContents()) {
                                if (item != null && item.getType() == Material.DIRT) {
                                    inChests += item.getAmount();
                                }
                            }
                        }
                    }
                }
            }
            long onGround = world.getEntities().stream()
                    .filter(e -> e instanceof org.bukkit.entity.Item)
                    .map(e -> ((org.bukkit.entity.Item) e).getItemStack())
                    .filter(i -> i.getType() == Material.DIRT)
                    .mapToLong(ItemStack::getAmount)
                    .sum();

            assertThat(inChests + onGround).isEqualTo(36L * 64);
            assertThat(inChests).isGreaterThan(0);
        }

        @Test
        @DisplayName("A PvE death with lives left respawns with protection effects")
        void respawnProtection() {
            settings.setPlayerLives(2);
            PlayerMock player = server.addPlayer("Unlucky");
            server.addPlayer("Other");
            plugin.getUHCManager().start();

            player.setHealth(0);
            // The client presses "Respawn" (MockBukkit can't auto-respawn)
            player.respawn();
            server.getScheduler().performTicks(3);

            assertThat(uhc(player).getLives()).isEqualTo(1);
            assertThat(player.hasPotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY)).isTrue();
            assertThat(player.hasPotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION)).isTrue();
        }
    }

    @Nested
    @DisplayName("Menu")
    class Menu {

        private PlayerMock admin;

        @BeforeEach
        void openMenu() {
            admin = server.addPlayer("Admin");
            admin.setOp(true);
            plugin.getMenuManager().openMainMenu(admin);
        }

        private InventoryView view() {
            return admin.getOpenInventory();
        }

        /** Fires a left click on a raw slot, exactly like the server would. */
        private void clickTop(int rawSlot) {
            InventoryView view = view();
            var slotType = rawSlot < view.getTopInventory().getSize()
                    ? org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER
                    : org.bukkit.event.inventory.InventoryType.SlotType.QUICKBAR;
            server.getPluginManager().callEvent(new org.bukkit.event.inventory.InventoryClickEvent(
                    view, slotType, rawSlot,
                    org.bukkit.event.inventory.ClickType.LEFT,
                    org.bukkit.event.inventory.InventoryAction.PICKUP_ALL));
        }

        @Test
        @DisplayName("The main menu is a UHC menu")
        void menuIsIdentifiedByHolder() {
            assertThat(view().getTopInventory().getHolder()).isInstanceOf(UHCMenuHolder.class);
        }

        @Test
        @DisplayName("Clicking the player's own inventory never triggers a menu action")
        void bottomInventoryClickIgnored() {
            var gameMode = settings.getGameMode();
            var teamMode = settings.getTeamMode();
            int teamSize = settings.getTeamSize();
            int lives = settings.getPlayerLives();
            int maxWorld = settings.getMaxWorldSize();
            int minWorld = settings.getMinWorldSize();

            // Raw slots after the menu are the player's own inventory. Their
            // inventory indexes (0-35) used to be treated as menu slots.
            int topSize = view().getTopInventory().getSize();
            for (int raw = topSize; raw < topSize + 36; raw++) {
                clickTop(raw);
            }

            assertThat(settings.getGameState()).isEqualTo(GameState.NONE);
            assertThat(settings.getGameMode()).isEqualTo(gameMode);
            assertThat(settings.getTeamMode()).isEqualTo(teamMode);
            assertThat(settings.getTeamSize()).isEqualTo(teamSize);
            assertThat(settings.getPlayerLives()).isEqualTo(lives);
            assertThat(settings.getMaxWorldSize()).isEqualTo(maxWorld);
            assertThat(settings.getMinWorldSize()).isEqualTo(minWorld);
            assertThat(view().getTopInventory().getHolder())
                    .isInstanceOfSatisfying(UHCMenuHolder.class, h -> assertThat(h.getContext()).isEqualTo("MAIN"));
        }

        @Test
        @DisplayName("Start button starts the game")
        void startButton() {
            clickTop(45);
            assertThat(settings.getGameState()).isEqualTo(GameState.IN_PROGRESS);
        }

        @Test
        @DisplayName("Game rules are locked while a game is running")
        void lockedDuringGame() {
            plugin.getUHCManager().start();
            plugin.getMenuManager().openMainMenu(admin);
            var before = settings.getGameMode();

            clickTop(0);

            assertThat(settings.getGameMode()).isEqualTo(before);
        }

        @Test
        @DisplayName("Cancel needs a confirmation click")
        void cancelNeedsConfirmation() {
            plugin.getUHCManager().start();
            plugin.getMenuManager().openMainMenu(admin);

            clickTop(47);
            assertThat(settings.getGameState()).isEqualTo(GameState.IN_PROGRESS);

            clickTop(47);
            assertThat(settings.getGameState()).isEqualTo(GameState.NONE);
        }

        @Test
        @DisplayName("Times are normalized (59 min + 1 min = 1 h 0 min)")
        void timeNormalization() {
            settings.setGameHours(0);
            settings.setGameMinutes(59);
            settings.setGameSeconds(0);
            plugin.getMenuManager().openTimeMenu(admin, "Game");

            clickTop(13);

            assertThat(settings.getGameHours()).isEqualTo(1);
            assertThat(settings.getGameMinutes()).isZero();
        }

        @Test
        @DisplayName("Menu changes are saved to settings.json")
        void menuChangesPersist() {
            int before = settings.getTeamSize();
            clickTop(2); // team size +1

            settings.setTeamSize(99);
            settings.load();

            assertThat(settings.getTeamSize()).isEqualTo(before + 1);
        }
    }

    @Nested
    @DisplayName("Persistence")
    class Persistence {

        @Test
        @DisplayName("A backup restores players without duplicates, paused")
        void backupRoundTrip() {
            PlayerMock p1 = server.addPlayer("Alice");
            PlayerMock p2 = server.addPlayer("Bob");
            plugin.getUHCManager().start();
            uhc(p1).setKills(3);
            uhc(p2).setLives(0);
            runSeconds(2);

            plugin.getBackupManager().saveGameState();
            assertThat(plugin.getBackupManager().loadGameState()).isTrue();

            assertThat(settings.getGameState()).isEqualTo(GameState.PAUSED);
            assertThat(plugin.getPlayerManager().getAllPlayers()).hasSize(2);
            assertThat(uhc(p1).getKills()).isEqualTo(3);
            assertThat(uhc(p2).isAlive()).isFalse();

            assertThat(plugin.getUHCManager().resume()).isTrue();
        }

        @Test
        @DisplayName("Disabled recipes stay disabled after reloading settings")
        void disabledRecipePersists() {
            BaseItem item = settings.getItems().get(0);
            settings.setItemEnabled(item, false);
            settings.save();

            settings.setItemEnabled(item, true);
            settings.load();

            assertThat(item.isEnabled()).isFalse();
        }

        @Test
        @DisplayName("A corrupt settings.json does not break the plugin")
        void corruptSettingsFile() throws Exception {
            java.io.File file = new java.io.File(plugin.getDataFolder(), "settings.json");
            file.getParentFile().mkdirs();
            java.nio.file.Files.writeString(file.toPath(), "{ this is not json");

            settings.load();

            assertThat(settings.getGameMode()).isNotNull();
            assertThat(settings.getTeamSize()).isPositive();
        }
    }
}
