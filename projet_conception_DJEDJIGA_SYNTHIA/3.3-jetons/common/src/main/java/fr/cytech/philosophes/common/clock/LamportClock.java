package fr.cytech.philosophes.common.clock;

/**
 * Horloge logique de Lamport, locale à un philosophe.
 *
 * Règles :
 *  - événement local ou envoi de message : H = H + 1
 *  - réception d'un message horodaté T     : H = max(H, T) + 1
 *
 * Propriété garantie : si a -> b (a "s'est produit avant" b), alors H(a) < H(b).
 * L'inverse est faux : H(a) < H(b) ne veut pas dire que a a causé b.
 *
 * Thread-safe (synchronized) : la boucle du philosophe et les threads HTTP peuvent
 * l'utiliser en même temps sans perdre d'incrément.
 */
public class LamportClock {

    private long time = 0;

    /** Valeur courante, sans la modifier. */
    public synchronized long current() {
        return time;
    }

    /**
     * Événement local ou envoi de message.
     * @return la nouvelle valeur de l'horloge (à mettre dans le message envoyé)
     */
    public synchronized long tick() {
        time++;
        return time;
    }

    /**
     * Réception d'un message portant l'horodatage {@code received}.
     * @return la nouvelle valeur de l'horloge
     */
    public synchronized long onReceive(long received) {
        time = Math.max(time, received) + 1;
        return time;
    }
}
