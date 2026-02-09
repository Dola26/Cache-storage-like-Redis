# LRU Cache (Redis-like Cache Storage)

A high-performance, thread-safe LRU (Least Recently Used) cache implementation in Java with Redis-like features.

## Features

- **LRU Eviction Policy**: Automatically removes least recently used entries when cache reaches capacity
- **TTL (Time-To-Live) Support**: Entries expire automatically after specified duration
- **Memory Management**: Tracks actual memory usage in bytes, not just entry count
- **Thread-Safe Operations**: Uses ReadWriteLock for concurrent read/write access
- **Disk Persistence**: Save and load cache state to/from disk
- **Automatic Cleanup**: Removes expired entries when cache reaches 95% capacity
- **Access Tracking**: Monitors last access time and access frequency

## Technology Stack

- Java 21
- Spring Boot 4.0.1
- Maven

## Architecture

The cache uses a combination of:
- **HashMap**: O(1) lookup time for cache entries
- **Doubly Linked List**: O(1) time for LRU ordering and eviction
- **ReadWriteLock**: Allows multiple concurrent readers while ensuring exclusive write access

## Installation

### Prerequisites
- Java 21 or higher
- Maven 3.6+

### Build

```bash
# Clone the repository
git clone https://github.com/Dola26/Cache-storage-like-Redis.git
cd Cache-storage-like-Redis

# Build the project
./mvnw clean install

# Run the application
./mvnw spring-boot:run
```

## Usage

### Basic Usage

```java
// Create cache with 1MB max memory
LRUCache<String, String> cache = new LRUCache<>(1024 * 1024);

// Put entry with 60 second TTL and 100 bytes size
cache.put("key1", "value1", 60000, 100);

// Get value
String value = cache.get("key1");

// Shutdown gracefully (saves to disk if configured)
cache.shutdown();
```

### With Persistence

```java
// Create cache with persistence enabled
LRUCache<String, String> cache = new LRUCache<>(
    1024 * 1024,
    "/path/to/cache.dat"
);

// Cache will automatically load from disk on startup
// and save to disk on shutdown
```

## Key Classes

### LRUCache
Main cache implementation with:
- `get(K key)`: Retrieve value and update access time
- `put(K key, V value, long ttlMillis, long sizeInBytes)`: Add/update entry
- `saveToDisk()`: Persist cache to disk
- `shutdown()`: Gracefully shutdown and save state

### CacheEntry
Represents a cache entry with:
- Key, value, and size
- Access tracking (time and frequency)
- TTL and expiration time
- Doubly linked list pointers for LRU ordering

## How It Works

1. **Entry Addition**: New entries are added to the front of the linked list
2. **Entry Access**: On access, entry moves to front (marking as recently used)
3. **Eviction**: When memory is full, removes entry from tail (least recently used)
4. **Expiration**: Expired entries are removed on access or during cleanup at 95% capacity
5. **Persistence**: On shutdown, saves all non-expired entries to disk

## Thread Safety

The cache uses `ReentrantReadWriteLock`:
- **Read operations**: Multiple threads can read simultaneously
- **Write operations**: Exclusive access ensures data consistency
- **Lock upgrading**: Seamlessly upgrades from read to write lock when needed

## Performance Characteristics

- **Get**: O(1) average case
- **Put**: O(1) average case (may trigger eviction)
- **Memory tracking**: Real-time byte-level memory usage
- **Cleanup**: O(n) when triggered at 95% capacity

## Project Structure

```
src/
├── main/java/com/dola/redis/
│   ├── RedisApplication.java   # Spring Boot application
│   ├── LRUCache.java            # Main cache implementation
│   ├── CacheEntry.java          # Cache entry model
│   └── LRUCacheTest.java        # Test demonstrations
└── test/java/com/dola/redis/
    └── RedisApplicationTests.java
```

## Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

## License

This project is open source and available under the MIT License.

## Author

Dola Pavan Kumar Kabotula

## Acknowledgments

Inspired by Redis and modern caching systems.
