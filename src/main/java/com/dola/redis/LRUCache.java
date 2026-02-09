package com.dola.redis;

import java.io.*;
import java.util.*;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe LRU Cache with TTL support, Memory Management, and Persistence
 *
 * Features:
 * - LRU (Least Recently Used) eviction policy
 * - TTL (Time-To-Live) with automatic expiration
 * - Memory management (track bytes, not just count)
 * - Automatic cleanup of expired entries at 95% capacity
 * - Thread-safe operations with ReadWriteLock
 * - Persistence to disk (save/load on shutdown/startup)
 */
public class LRUCache<K, V> {
    private long maxMemoryBytes;
    private long currentMemoryUsed;
    private HashMap<K, CacheEntry<K, V>> cache;
    private CacheEntry<K, V> head;
    private CacheEntry<K, V> tail;
    private String persistenceFilePath;

    // Thread-safety: ReadWriteLock allows multiple readers, exclusive writer
    // Why ReadWriteLock? Multiple threads can read simultaneously, but writes are exclusive
    private ReadWriteLock lock = new ReentrantReadWriteLock();

    public LRUCache(long maxMemoryBytes) {
        this(maxMemoryBytes, null);
    }

    public LRUCache(long maxMemoryBytes, String persistenceFilePath) {
        this.maxMemoryBytes = maxMemoryBytes;
        this.currentMemoryUsed = 0;
        this.persistenceFilePath = persistenceFilePath;
        this.cache = new HashMap<>();
        this.head = null;
        this.tail = null;

        // Load cache from disk on startup if file exists
        if (persistenceFilePath != null) {
            loadFromDisk();
        }
    }

    /**
     * Get value from cache
     * Thread-safe: Uses read lock (multiple threads can read simultaneously)
     */
    public V get(K key) {
        lock.readLock().lock();
        try {
            if (!cache.containsKey(key)) {
                return null;
            }

            CacheEntry<K, V> entry = cache.get(key);

            // Check if expired
            if (entry.isExpired()) {
                lock.readLock().unlock();
                lock.writeLock().lock();
                try {
                    cache.remove(key);
                    removeNodeFromLinkedList(entry);
                    return null;
                } finally {
                    lock.writeLock().unlock();
                    lock.readLock().lock();
                }
            }

            // Move to front (mark as recently used)
            lock.readLock().unlock();
            lock.writeLock().lock();
            try {
                moveToFront(entry);
                return entry.value;
            } finally {
                lock.writeLock().unlock();
            }
        } finally {
            if (lock.readLock() != null) {
                try {
                    lock.readLock().unlock();
                } catch (Exception e) {
                    // Already unlocked
                }
            }
        }
    }

    /**
     * Put entry in cache with TTL and size
     * Thread-safe: Uses write lock (exclusive access)
     */
    public void put(K key, V value, long ttlMillis, long sizeInBytes) {
        lock.writeLock().lock();
        try {
            // Handle existing key - update value and TTL
            if (cache.containsKey(key)) {
                CacheEntry<K, V> entry = cache.get(key);

                // Subtract old size
                currentMemoryUsed -= entry.sizeInBytes;

                // Update entry
                entry.value = value;
                entry.sizeInBytes = sizeInBytes;
                entry.expirationTime = System.currentTimeMillis() + ttlMillis;
                entry.updateAccess();
                moveToFront(entry);

                // Add new size
                currentMemoryUsed += sizeInBytes;
            } else {
                // New entry - make space if necessary
                while (currentMemoryUsed + sizeInBytes >= maxMemoryBytes) {
                    evictTail();
                }

                CacheEntry<K, V> newEntry = new CacheEntry<>(key, value, ttlMillis, sizeInBytes);
                addToFront(newEntry);
                cache.put(key, newEntry);
                currentMemoryUsed += sizeInBytes;
            }

            // Trigger cleanup if at 95% capacity (only remove expired entries)
            if (currentMemoryUsed > maxMemoryBytes * 0.95) {
                cleanupExpiredEntries();
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Move entry to front of linked list (most recently used)
     * Called during access or update
     */
    private void moveToFront(CacheEntry<K, V> entry) {
        // Remove from current position
        if (entry.prev != null) {
            entry.prev.next = entry.next;
        }

        if (entry.next != null) {
            entry.next.prev = entry.prev;
        }

        // Update tail if entry was tail
        if (entry == tail) {
            tail = entry.prev;
        }

        // Add to front
        entry.prev = null;
        entry.next = head;

        if (head != null) {
            head.prev = entry;
        }

        head = entry;

        // Update tail if list was empty
        if (tail == null) {
            tail = entry;
        }
    }

    /**
     * Add new entry to front of linked list
     */
    private void addToFront(CacheEntry<K, V> entry) {
        if (head != null) {
            head.prev = entry;
        }

        entry.next = head;
        head = entry;

        if (tail == null) {
            tail = entry;
        }
    }

    /**
     * Remove least recently used entry (tail)
     */
    private void evictTail() {
        if (tail != null) {
            cache.remove(tail.key);
            currentMemoryUsed -= tail.sizeInBytes;
            tail = tail.prev;

            if (tail != null) {
                tail.next = null;
            } else {
                head = null;
            }
        }
    }

    /**
     * Remove a node from linked list
     * Updates currentMemoryUsed and head/tail pointers
     */
    private void removeNodeFromLinkedList(CacheEntry<K, V> node) {
        currentMemoryUsed -= node.sizeInBytes;

        if (node.prev != null) {
            node.prev.next = node.next;
        }

        if (node.next != null) {
            node.next.prev = node.prev;
        }

        if (node == head) {
            head = node.next;
        }

        if (node == tail) {
            tail = node.prev;
        }
    }

    /**
     * Remove all expired entries from cache
     * Called when cache reaches 95% capacity
     */
    private void cleanupExpiredEntries() {
        CacheEntry<K, V> current = tail;

        while (current != null) {
            if (current.isExpired()) {
                cache.remove(current.key);
                CacheEntry<K, V> prev = current.prev;
                removeNodeFromLinkedList(current);
                current = prev;
            } else {
                current = current.prev;
            }
        }
    }

    /**
     * Save all non-expired entries to disk
     * Called on shutdown
     * Format: JSON-like structure with key, value, ttl, size
     */
    public void saveToDisk() {
        if (persistenceFilePath == null) {
            return;
        }

        lock.readLock().lock();
        try {
            StringBuilder sb = new StringBuilder();
            CacheEntry<K, V> current = head;

            // Iterate through linked list (most recent to least recent)
            while (current != null) {
                // Only save non-expired entries
                if (!current.isExpired()) {
                    long remainingTTL = current.expirationTime - System.currentTimeMillis();
                    sb.append(current.key).append("|")
                            .append(current.value).append("|")
                            .append(remainingTTL).append("|")
                            .append(current.sizeInBytes).append("\n");
                }
                current = current.next;
            }

            // Write to file
            try (FileWriter fw = new FileWriter(persistenceFilePath)) {
                fw.write(sb.toString());
            } catch (IOException e) {
                System.err.println("Error saving cache to disk: " + e.getMessage());
            }
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Load cache from disk on startup
     * Reads entries saved in format: key|value|ttl|size
     */
    private void loadFromDisk() {
        File file = new File(persistenceFilePath);
        if (!file.exists()) {
            return;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;

                String[] parts = line.split("\\|");
                if (parts.length == 4) {
                    K key = (K) parts[0];
                    V value = (V) parts[1];
                    long ttl = Long.parseLong(parts[2]);
                    long size = Long.parseLong(parts[3]);

                    // Only load if TTL is still valid
                    if (ttl > 0) {
                        put(key, value, ttl, size);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error loading cache from disk: " + e.getMessage());
        }
    }

    /**
     * Graceful shutdown: save cache and cleanup
     */
    public void shutdown() {
        lock.writeLock().lock();
        try {
            saveToDisk();
            cache.clear();
            head = null;
            tail = null;
            currentMemoryUsed = 0;
        } finally {
            lock.writeLock().unlock();
        }
    }

    // Getters for testing
    public long getCurrentMemoryUsed() {
        lock.readLock().lock();
        try {
            return currentMemoryUsed;
        } finally {
            lock.readLock().unlock();
        }
    }

    public long getMaxMemoryBytes() {
        return maxMemoryBytes;
    }

    public int getCacheSize() {
        lock.readLock().lock();
        try {
            return cache.size();
        } finally {
            lock.readLock().unlock();
        }
    }
}

