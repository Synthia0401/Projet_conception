package fr.cytech.philosophes.philosopher.token;

import java.util.List;
import java.util.Random;

/**
 * Partie 3.3 – règle d'attribution automatique des deux fourchettes à un philosophe qui a faim.
 *
 * Le sujet autorise « deux fourchettes quelconques, sans contrainte de voisinage ». La règle est
 * appliquée par le DEMANDEUR, qui annonce ses fourchettes dans sa demande : les autres n'ont pas besoin
 * de la connaître. Le protocole fonctionne donc avec n'importe quelle règle.
 */
public interface ForkAssignment {

    /** Les deux fourchettes (distinctes, triées) du repas numéro {@code meal} du philosophe. */
    List<Integer> forksFor(int philosopherId, long meal);

    /** P_i utilise F_i et F_(i+1) mod N : la table ronde classique. */
    static ForkAssignment neighbors(int n) {
        return (id, meal) -> sorted(id % n, (id + 1) % n);
    }

    /**
     * Deux fourchettes quelconques, tirées à chaque repas. Pseudo-aléatoire mais DÉTERMINISTE
     * (graine = id et numéro de repas) : une exécution est reproductible.
     */
    static ForkAssignment random(int n) {
        return (id, meal) -> {
            Random rnd = new Random(31L * id + 1_000_003L * meal);
            int a = rnd.nextInt(n);
            int b = rnd.nextInt(n - 1);
            if (b >= a) b++;
            return sorted(a, b);
        };
    }

    static ForkAssignment of(String rule, int n) {
        if (n < 2) throw new IllegalArgumentException("Il faut au moins 2 fourchettes");
        return "RANDOM".equalsIgnoreCase(rule) ? random(n) : neighbors(n);
    }

    private static List<Integer> sorted(int a, int b) {
        return a < b ? List.of(a, b) : List.of(b, a);
    }
}
