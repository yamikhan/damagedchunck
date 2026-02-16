package me.yamikingg.damagedchunk;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashSet;
import java.util.Set;

public class Damagedchunk extends JavaPlugin implements Listener {

    // Stores chunks currently scheduled to prevent duplicate tasks
    private final Set<String> scheduledChunks = new HashSet<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("DamagedChunk plugin enabled!");
        getLogger().warning("WARNING: This plugin will CLEAR blocks in chunks. Back up your world!");
    }

    @Override
    public void onDisable() {
        getLogger().info("DamagedChunk plugin disabled!");
    }

    @EventHandler
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        // Ignore creative/spectator mode
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }

        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) return;

        int chunkX = loc.getChunk().getX();
        int chunkZ = loc.getChunk().getZ();
        String chunkKey = world.getName() + ":" + chunkX + ":" + chunkZ;

        // If this chunk is already scheduled, do nothing
        if (scheduledChunks.contains(chunkKey)) {
            return;
        }

        scheduledChunks.add(chunkKey);

        player.sendMessage(ChatColor.RED + "⚠ WARNING! This chunk will be destroyed in 5 seconds!");

        // Start the task (Runs every 5 ticks)
        new ChunkDestroyTask(world, chunkX, chunkZ, chunkKey).runTaskTimer(this, 0L, 5L);
    }

    private class ChunkDestroyTask extends BukkitRunnable {
        private final World world;
        private final int chunkX;
        private final int chunkZ;
        private final String chunkKey;

        private int ticksElapsed = 0;
        private boolean isBorderVisible = true; // Start ON

        public ChunkDestroyTask(World world, int chunkX, int chunkZ, String chunkKey) {
            this.world = world;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.chunkKey = chunkKey;
        }

        @Override
        public void run() {
            ticksElapsed += 5;

            // BLINKING LOGIC: Toggle every 10 ticks (0.5 seconds)
            if (ticksElapsed % 10 == 0) {
                isBorderVisible = !isBorderVisible;
            }

            // Draw Border ONLY if Visible
            if (isBorderVisible) {
                drawChunkBorder();
            }

            // DELETE CHUNK after 5 seconds (100 ticks)
            if (ticksElapsed >= 100) {
                deleteChunkContent();
                this.cancel();
                scheduledChunks.remove(chunkKey);
            }
        }

        private void deleteChunkContent() {
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                world.loadChunk(chunkX, chunkZ);
            }

            Chunk chunk = world.getChunkAt(chunkX, chunkZ);

            // 1. Remove Entities
            for (Entity entity : chunk.getEntities()) {
                if (entity instanceof Player) continue;
                entity.remove();
            }

            // 2. Clear Blocks (Set to Air)
            int minY = world.getMinHeight() + 1;
            int maxY = world.getMaxHeight();

            for (int y = minY; y < maxY; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        Block block = chunk.getBlock(x, y, z);
                        if (block.getType() != Material.AIR) {
                            block.setType(Material.AIR, false);
                        }
                    }
                }
            }

            world.playSound(chunk.getBlock(8, 64, 8).getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 1.0f, 0.5f);
            getLogger().info("Chunk " + chunkKey + " cleared.");
        }

        private void drawChunkBorder() {
            int minX = chunkX * 16;
            int minZ = chunkZ * 16;
            int maxX = minX + 15;
            int maxZ = minZ + 15;

            int minY = world.getMinHeight();
            int maxY = world.getMaxHeight();

            // Draw lines every 4 blocks vertically
            for (int y = minY; y < maxY; y += 4) {
                spawnLine(minX, minX, minZ, maxZ, y);
                spawnLine(maxX, maxX, minZ, maxZ, y);
                spawnLine(minX, maxX, minZ, minZ, y);
                spawnLine(minX, maxX, maxZ, maxZ, y);
            }
        }

        private void spawnLine(int x1, int x2, int z1, int z2, int y) {
            int dx = Math.abs(x2 - x1);
            int dz = Math.abs(z2 - z1);

            if (dx >= dz) {
                int step = x2 > x1 ? 1 : -1;
                for (int x = x1; x != (x2 + step); x += step) {
                    if (x % 2 == 0) spawnParticle(x, y, z1);
                }
            } else {
                int step = z2 > z1 ? 1 : -1;
                for (int z = z1; z != (z2 + step); z += step) {
                    if (z % 2 == 0) spawnParticle(x1, y, z);
                }
            }
        }

        private void spawnParticle(int x, int y, int z) {
            Location loc = new Location(world, x + 0.5, y, z + 0.5);

            // Using FLAME for Red/Orange warning color (Guaranteed to exist)
            // Data is null because FLAME doesn't need options
            world.spawnParticle(Particle.FLAME, loc, 1, 0, 0, 0, 0, null);
        }
    }
}