package ma.crediz.app.credit;

/**
 * Statuts d'une demande de crédit (EF-20). Statuts indicatifs, susceptibles
 * d'évoluer selon les processus internes SOFAC.
 */
public enum RequestStatus {

    SUBMITTED("Soumise"),
    IN_REVIEW("En cours de traitement"),
    DOCS_PENDING("Documents en attente"),
    APPROVED("Validée"),
    REJECTED("Rejetée"),
    CANCELLED("Annulée"),
    EXECUTED("Exécutée");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
