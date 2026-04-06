
import java.util.*;

// =========================
// Database Interface
// =========================
interface Database {
    String fetch(String key);
    void save(String key, String value);
}

class InMemoryDatabase implements Database {
    private final Map<String, String> storage = new HashMap<>();

    @Override
    public String fetch(String key) {
        System.out.println("DB Fetch -> " + key);
        return storage.get(key);
    }

    @Override
    public void save(String key, String value) {
        storage.put(key, value);
    }
}

// =========================
// Distribution Strategy
// =========================
interface DistributionStrategy {
    CacheNode getNode(String key, List<CacheNode> nodes);
}

// Current implementation: hash(key) % numberOfNodes
class ModuloDistributionStrategy implements DistributionStrategy {
    @Override
    public CacheNode getNode(String key, List<CacheNode> nodes) {
        int index = Math.abs(key.hashCode()) % nodes.size();
        return nodes.get(index);
    }
}

// Example future strategy
// class ConsistentHashingStrategy implements DistributionStrategy { ... }

// =========================
// Eviction Policy
// =========================
interface EvictionPolicy {
    void keyAccessed(String key);
    void keyAdded(String key);
    void keyRemoved(String key);
    String evictKey();
}

// Current implementation: LRU
class LRUEvictionPolicy implements EvictionPolicy {
    private final LinkedHashSet<String> order = new LinkedHashSet<>();

    @Override
    public void keyAccessed(String key) {
        order.remove(key);
        order.add(key);
    }

    @Override
    public void keyAdded(String key) {
        order.remove(key);
        order.add(key);
    }

    @Override
    public void keyRemoved(String key) {
        order.remove(key);
    }

    @Override
    public String evictKey() {
        String oldest = order.iterator().next();
        order.remove(oldest);
        return oldest;
    }
}

// Example future policy
// class LFUEvictionPolicy implements EvictionPolicy { ... }

// =========================
// Cache Node
// =========================
class CacheNode {
    private final String nodeId;
    private final int capacity;
    private final Map<String, String> cache;
    private final EvictionPolicy evictionPolicy;

    public CacheNode(String nodeId, int capacity, EvictionPolicy evictionPolicy) {
        this.nodeId = nodeId;
        this.capacity = capacity;
        this.evictionPolicy = evictionPolicy;
        this.cache = new HashMap<>();
    }

    public String getNodeId() {
        return nodeId;
    }

    public String get(String key) {
        if (!cache.containsKey(key)) {
            return null;
        }

        evictionPolicy.keyAccessed(key);
        return cache.get(key);
    }

    public void put(String key, String value) {
        if (cache.containsKey(key)) {
            cache.put(key, value);
            evictionPolicy.keyAccessed(key);
            return;
        }

        if (cache.size() >= capacity) {
            String evict = evictionPolicy.evictKey();
            cache.remove(evict);
            System.out.println("Evicted key = " + evict + " from " + nodeId);
        }

        cache.put(key, value);
        evictionPolicy.keyAdded(key);
    }

    public void printState() {
        System.out.println(nodeId + " -> " + cache);
    }
}

// =========================
// Distributed Cache
// =========================
class DistributedCache {
    private final List<CacheNode> nodes;
    private final DistributionStrategy distributionStrategy;
    private final Database database;

    public DistributedCache(int numberOfNodes,
                            int capacityPerNode,
                            DistributionStrategy distributionStrategy,
                            Database database) {

        this.nodes = new ArrayList<>();
        this.distributionStrategy = distributionStrategy;
        this.database = database;

        for (int i = 0; i < numberOfNodes; i++) {
            nodes.add(new CacheNode(
                    "Node-" + i,
                    capacityPerNode,
                    new LRUEvictionPolicy()
            ));
        }
    }

    public String get(String key) {
        CacheNode node = distributionStrategy.getNode(key, nodes);

        String value = node.get(key);

        if (value != null) {
            System.out.println("Cache Hit -> " + key + " from " + node.getNodeId());
            return value;
        }

        System.out.println("Cache Miss -> " + key);

        // Fetch from DB
        value = database.fetch(key);

        if (value != null) {
            node.put(key, value);
        }

        return value;
    }

    public void put(String key, String value) {
        CacheNode node = distributionStrategy.getNode(key, nodes);

        node.put(key, value);

        // Assumption: database is also updated
        database.save(key, value);

        System.out.println("Stored key = " + key + " in " + node.getNodeId());
    }

    public void printCacheState() {
        for (CacheNode node : nodes) {
            node.printState();
        }
    }
}

// =========================
// Demo
// =========================
public class DistributedCacheDemo {
    public static void main(String[] args) {

        Database db = new InMemoryDatabase();

        DistributedCache cache = new DistributedCache(
                3,                              // number of nodes
                2,                              // capacity per node
                new ModuloDistributionStrategy(),
                db
        );

        cache.put("A", "Apple");
        cache.put("B", "Ball");
        cache.put("C", "Cat");
        cache.put("D", "Dog");

        System.out.println();
        cache.printCacheState();

        System.out.println();
        System.out.println("Get A -> " + cache.get("A"));
        System.out.println("Get C -> " + cache.get("C"));

        // This may trigger LRU eviction inside one node
        cache.put("E", "Elephant");

        System.out.println();
        cache.printCacheState();
    }
}