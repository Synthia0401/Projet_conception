package fr.cytech.philosophes.philosopher.config;

/** Une valeur par partie du sujet. Sélectionnée par la propriété philosopher.mode. */
public enum Mode {
    /** Partie 1 : philosophes gâtés, aucune ressource partagée. */
    SPOILED,
    /** Partie 2 : une fourchette après l'autre via le superviseur. */
    SUPERVISOR_ONE_BY_ONE,
    /** Partie 3.1 / 3.2 : les deux fourchettes en une requête au superviseur. */
    SUPERVISOR_PAIR,
    /** Partie 3.3 : protocole distribué par jetons, sans superviseur. */
    TOKEN,
    /** Partie 3.4 : verrous distribués ZooKeeper. */
    ZOOKEEPER
}
