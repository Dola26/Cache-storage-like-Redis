package com.dola.redis;

public class CacheEntry<K, V> {
    K key;
    V value;
    long lastAccessTime;
    int accessFrequency;
    public long expirationTime;
    long sizeInBytes;
    // Doubly linked list pointers
    CacheEntry<K, V> prev;
    CacheEntry<K, V> next;

    // Constructor
    public CacheEntry(K key, V value, long ttlMillis, long sizeInBytes) {
        this.key = key;
        this.value = value;
        this.lastAccessTime = System.currentTimeMillis();
        this.accessFrequency = 1;
        this.expirationTime = System.currentTimeMillis() + ttlMillis;
        this.sizeInBytes = sizeInBytes;
        this.prev = null;
        this.next = null;
    }

    // Update access time and frequency when entry is accessed
    public void updateAccess() {
        this.lastAccessTime = System.currentTimeMillis();
        this.accessFrequency++;
    }
    public boolean isExpired() {
        return System.currentTimeMillis() > expirationTime;
    }
}
