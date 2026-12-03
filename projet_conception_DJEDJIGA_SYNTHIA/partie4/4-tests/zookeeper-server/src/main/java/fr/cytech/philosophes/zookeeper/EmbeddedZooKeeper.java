package fr.cytech.philosophes.zookeeper;

import org.apache.curator.test.TestingServer;

/**
 * Serveur ZooKeeper embarqué (un seul nœud, données en dossier temporaire) pour la démo de la partie 3.4.
 * Usage : java -jar zookeeper-server/target/zookeeper-server-0.0.1-SNAPSHOT.jar   (port : ZK_PORT, défaut 2181)
 *
 * Limite : un seul serveur = point unique de défaillance. En production, ZooKeeper tourne en cluster
 * de 3 ou 5 serveurs (un quorum majoritaire doit être disponible).
 */
public final class EmbeddedZooKeeper {

    private EmbeddedZooKeeper() {
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("ZK_PORT", "2181"));
        TestingServer server = new TestingServer(port, true);
        System.out.println("ZooKeeper embarqué prêt sur " + server.getConnectString());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.close();
            } catch (Exception ignored) {
            }
        }));
        Thread.currentThread().join();
    }
}
