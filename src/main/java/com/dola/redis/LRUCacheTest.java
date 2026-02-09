package com.dola.redis;

import java.util.concurrent.*;

/**
 * Comprehensive tests for LRUCache demonstrating:
 * - Basic LRU eviction
 * - TTL expiration
 * - Memory management
 * - Persistence (save/load)
 * - Thread-safety (concurrent access)
 */
public class LRUCacheTest {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== LRU Cache with TTL, Memory Management, Persistence & Concurrency ===\n");

        // Test 1: Basic LRU with Memory Management
        testBasicLRUWithMemory();

        // Test 2: TTL Expiration
        testTTLExpiration();

        // Test 3: Persistence
        testPersistence();

        // Test 4: Concurrency (Multiple threads)
        testConcurrency();
    }

    /**
     * Test 1: Basic LRU eviction with memory management
     */
    public static void testBasicLRUWithMemory() {
        System.out.println("--- Test 1: Basic LRU with Memory Management ---");

        LRUCache<String, String> cache = new LRUCache<>(1000);  // 1000 bytes max

        // Add entries
        cache.put("entry1", "value1", 60000, 400);  // 400 bytes, 60 second TTL
        System.out.println("After entry1: Memory used = " + cache.getCurrentMemoryUsed() + " bytes");

        cache.put("entry2", "value2", 60000, 400);  // 400 bytes
        System.out.println("After entry2: Memory used = " + cache.getCurrentMemoryUsed() + " bytes");

        cache.put("entry3", "value3", 60000, 400);  // 400 bytes
        System.out.println("After entry3: Memory used = " + cache.getCurrentMemoryUsed() + " bytes");

        // This will trigger eviction (entry1 is LRU, will be evicted)
        cache.put("entry4", "value4", 60000, 300);  // 300 bytes - triggers while loop
        System.out.println("After entry4: Memory used = " + cache.getCurrentMemoryUsed() + " bytes");
        System.out.println("Cache size: " + cache.getCacheSize() + " entries");

        // Verify which entries remain
        System.out.println("entry1: " + cache.get("entry1"));  // Should be null (evicted)
        System.out.println("entry2: " + cache.get("entry2"));  // Should exist
        System.out.println("entry3: " + cache.get("entry3"));  // Should exist
        System.out.println("entry4: " + cache.get("entry4"));  // Should exist
        System.out.println();
    }

    /**
     * Test 2: TTL expiration
     */
    public static void testTTLExpiration() throws InterruptedException {
        System.out.println("--- Test 2: TTL Expiration ---");

        LRUCache<String, String> cache = new LRUCache<>(1000);

        // Add entries with short TTL
        cache.put("token1", "jwt123", 2000, 100);  // 2 second TTL
        cache.put("token2", "jwt456", 2000, 100);
        System.out.println("After adding tokens: " + cache.getCacheSize() + " entries");

        System.out.println("token1: " + cache.get("token1"));  // Should exist

        System.out.println("Waiting 3 seconds for TTL to expire...");
        Thread.sleep(3000);

        System.out.println("token1 after expiration: " + cache.get("token1"));  // Should be null
        System.out.println("token2 after expiration: " + cache.get("token2"));  // Should be null
        System.out.println("Cache size after expiration: " + cache.getCacheSize());
        System.out.println();
    }

    /**
     * Test 3: Persistence (save and load)
     */
    public static void testPersistence() throws InterruptedException {
        System.out.println("--- Test 3: Persistence (Save/Load) ---");

        String persistenceFile = "./cache_backup.dat";

        // Create cache and add entries
        LRUCache<String, String> cache1 = new LRUCache<>(1000, persistenceFile);
        cache1.put("user1", "Alice", 60000, 100);
        cache1.put("user2", "Bob", 60000, 100);
        cache1.put("user3", "Charlie", 60000, 100);
        System.out.println("Cache 1: Added 3 entries");
        System.out.println("Cache 1 size before save: " + cache1.getCacheSize());

        // Save to disk
        cache1.saveToDisk();
        System.out.println("Cache saved to disk");

        // Create new cache and load from disk
        LRUCache<String, String> cache2 = new LRUCache<>(1000, persistenceFile);
        System.out.println("Cache 2: Loaded from disk");
        System.out.println("Cache 2 size after load: " + cache2.getCacheSize());

        // Verify data persisted
        System.out.println("user1: " + cache2.get("user1"));  // Should be Alice
        System.out.println("user2: " + cache2.get("user2"));  // Should be Bob
        System.out.println("user3: " + cache2.get("user3"));  // Should be Charlie

        cache1.shutdown();
        cache2.shutdown();
        System.out.println();
    }

    /**
     * Test 4: Concurrency (multiple threads accessing cache simultaneously)
     */
    public static void testConcurrency() throws InterruptedException {
        System.out.println("--- Test 4: Concurrency (Thread-Safe) ---");

        LRUCache<String, String> cache = new LRUCache<>(10000);  // 10KB cache

        // Create thread pool for concurrent operations
        ExecutorService executor = Executors.newFixedThreadPool(5);

        // Simulate 5 threads doing concurrent reads/writes
        for (int threadId = 0; threadId < 5; threadId++) {
            final int tid = threadId;

            executor.submit(() -> {
                try {
                    // Each thread adds and retrieves entries
                    for (int i = 0; i < 10; i++) {
                        String key = "key_" + tid + "_" + i;
                        String value = "value_" + tid + "_" + i;

                        // Write operation (uses write lock)
                        cache.put(key, value, 60000, 100);

                        // Read operation (uses read lock)
                        String retrieved = cache.get(key);

                        if (i % 3 == 0) {
                            System.out.println("Thread " + tid + ": Put and retrieved " + key);
                        }

                        Thread.sleep(10);  // Simulate some work
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        // Wait for all threads to complete
        executor.shutdown();
        executor.awaitTermination(30, TimeUnit.SECONDS);

        System.out.println("All threads completed");
        System.out.println("Final cache size: " + cache.getCacheSize() + " entries");
        System.out.println("Final memory used: " + cache.getCurrentMemoryUsed() + " bytes");
        System.out.println();
    }
}
