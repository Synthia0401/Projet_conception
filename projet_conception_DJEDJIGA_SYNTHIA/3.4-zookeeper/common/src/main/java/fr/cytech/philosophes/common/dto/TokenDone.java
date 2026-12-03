package fr.cytech.philosophes.common.dto;

/**
 * Partie 3.3 – message DONE, diffusé quand une demande est satisfaite (le demandeur a ses deux jetons
 * et commence à manger) : les autres retirent cette demande de leur file.
 *
 * @param requesterId demandeur
 * @param timestamp   horodatage de la demande satisfaite
 */
public record TokenDone(int requesterId, long timestamp) {
}
