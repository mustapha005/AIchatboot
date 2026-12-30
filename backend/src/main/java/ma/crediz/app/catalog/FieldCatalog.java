package ma.crediz.app.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.crediz.app.rag.TextUtil;
import org.springframework.stereotype.Component;

/**
 * Source unique de vérité pour les champs du formulaire de demande de crédit
 * (cf. base de connaissances CREDIZ, sections 8 et 9) : clés canoniques,
 * libellés, groupes, types de validation et exemples.
 */
@Component
public class FieldCatalog {

    public static final String GROUP_IDENTITE = "Identité";
    public static final String GROUP_COORDONNEES = "Coordonnées";
    public static final String GROUP_PRO = "Situation professionnelle";
    public static final String GROUP_FINANCES = "Situation financière";
    public static final String GROUP_CREDIT = "Détails du crédit";
    public static final String GROUP_VEHICULE = "Véhicule";

    public static final List<FieldSpec> FIELDS = List.of(
        new FieldSpec("civilite", "Civilité", GROUP_IDENTITE, FieldType.CIVILITE, "M. ou Mme"),
        new FieldSpec("nom", "Nom", GROUP_IDENTITE, FieldType.TEXT, "BENALI"),
        new FieldSpec("prenom", "Prénom", GROUP_IDENTITE, FieldType.TEXT, "Youssef"),
        new FieldSpec("age", "Âge", GROUP_IDENTITE, FieldType.AGE, "30"),
        new FieldSpec("dateNaissance", "Date de naissance", GROUP_IDENTITE, FieldType.DATE_BIRTH, "15/03/1990"),
        new FieldSpec("lieuNaissance", "Lieu de naissance", GROUP_IDENTITE, FieldType.TEXT, "Casablanca"),
        new FieldSpec("cin", "Numéro CIN", GROUP_IDENTITE, FieldType.CIN, "AB123456"),
        new FieldSpec("cinExpiration", "Date d'expiration de la CIN", GROUP_IDENTITE, FieldType.DATE_FUTURE, "20/12/2028"),
        new FieldSpec("situationFamiliale", "Situation familiale", GROUP_IDENTITE, FieldType.TEXT, "Marié(e)"),
        new FieldSpec("nbEnfants", "Enfants à charge", GROUP_IDENTITE, FieldType.INT, "2"),
        new FieldSpec("nationalite", "Nationalité", GROUP_IDENTITE, FieldType.TEXT, "Marocaine"),
        new FieldSpec("adresse", "Adresse", GROUP_COORDONNEES, FieldType.TEXT, "12, rue Ibn Battouta"),
        new FieldSpec("ville", "Ville", GROUP_COORDONNEES, FieldType.TEXT, "Casablanca"),
        new FieldSpec("codePostal", "Code postal", GROUP_COORDONNEES, FieldType.INT, "20000"),
        new FieldSpec("telephone", "Téléphone mobile", GROUP_COORDONNEES, FieldType.PHONE_MOBILE, "0661234567"),
        new FieldSpec("telephoneFixe", "Téléphone fixe", GROUP_COORDONNEES, FieldType.PHONE_ANY, "0522123456"),
        new FieldSpec("email", "E-mail personnel", GROUP_COORDONNEES, FieldType.EMAIL, "youssef@email.com"),
        new FieldSpec("categoriePro", "Catégorie professionnelle", GROUP_PRO, FieldType.TEXT, "Salarié secteur privé"),
        new FieldSpec("employeur", "Employeur / Raison sociale", GROUP_PRO, FieldType.TEXT, "Société XYZ SARL"),
        new FieldSpec("secteurActivite", "Secteur d'activité", GROUP_PRO, FieldType.TEXT, "Commerce"),
        new FieldSpec("anciennete", "Ancienneté (années)", GROUP_PRO, FieldType.INT, "3"),
        new FieldSpec("typeContrat", "Type de contrat", GROUP_PRO, FieldType.TEXT, "CDI"),
        new FieldSpec("revenuMensuel", "Revenu mensuel net (DH)", GROUP_FINANCES, FieldType.MONEY, "8500"),
        new FieldSpec("autresRevenus", "Autres revenus (DH)", GROUP_FINANCES, FieldType.MONEY, "2000"),
        new FieldSpec("charges", "Charges mensuelles (DH)", GROUP_FINANCES, FieldType.MONEY, "1200"),
        new FieldSpec("rib", "RIB bancaire (24 chiffres)", GROUP_FINANCES, FieldType.RIB, "007780000123456789000126"),
        new FieldSpec("banque", "Banque domiciliataire", GROUP_FINANCES, FieldType.TEXT, "Attijariwafa Bank"),
        new FieldSpec("autresCredits", "Autres crédits en cours", GROUP_FINANCES, FieldType.TEXT, "Non"),
        new FieldSpec("montant", "Montant souhaité (DH)", GROUP_CREDIT, FieldType.MONEY, "50000"),
        new FieldSpec("duree", "Durée de remboursement (mois)", GROUP_CREDIT, FieldType.DURATION_MONTHS, "36"),
        new FieldSpec("objetCredit", "Objet du crédit", GROUP_CREDIT, FieldType.TEXT, "Achat d'un véhicule d'occasion"),
        new FieldSpec("apport", "Apport personnel (DH)", GROUP_CREDIT, FieldType.MONEY, "10000"),
        new FieldSpec("mensualiteSouhaitee", "Mensualité souhaitée (DH)", GROUP_CREDIT, FieldType.MONEY, "1500"),
        new FieldSpec("montantARacheter", "Montant à racheter (DH)", GROUP_CREDIT, FieldType.MONEY, "80000"),
        new FieldSpec("marque", "Marque du véhicule", GROUP_VEHICULE, FieldType.TEXT, "Dacia"),
        new FieldSpec("modele", "Modèle du véhicule", GROUP_VEHICULE, FieldType.TEXT, "Logan"),
        new FieldSpec("anneeVehicule", "Année du véhicule", GROUP_VEHICULE, FieldType.YEAR, "2022"),
        new FieldSpec("typeVehicule", "Type de véhicule", GROUP_VEHICULE, FieldType.VEHICLE_TYPE, "Neuf ou Occasion"),
        new FieldSpec("prixAchat", "Prix d'achat du véhicule (DH)", GROUP_VEHICULE, FieldType.MONEY, "120000"),
        new FieldSpec("vendeur", "Vendeur / Concessionnaire", GROUP_VEHICULE, FieldType.TEXT, "Auto Hall Casablanca")
    );

    private static final Map<String, FieldSpec> BY_KEY =
            FIELDS.stream().collect(Collectors.toUnmodifiableMap(FieldSpec::key, Function.identity()));

    /**
     * Champs minimums pour constituer un dossier "piste" exploitable : le reste
     * (identité complète, adresse, revenus détaillés, RIB...) est volontairement
     * laissé optionnel et complété en agence avec les justificatifs, l'objectif
     * étant de convertir un maximum de clients rapidement plutôt que de les
     * décourager avec un long formulaire.
     */
    public static final List<String> BASE_REQUIRED = List.of(
        "prenom", "nom", "age", "telephone", "email", "montant", "duree", "autresCredits");

    public static final List<String> VEHICLE_REQUIRED = List.of("typeVehicule");

    /** Le leasing professionnel n'a pas de parcours en ligne complet : un conseiller rappelle le client. */
    public static final List<String> LEASING_PRO_REQUIRED = List.of(
        "nom", "prenom", "telephone", "email", "employeur", "montant", "objetCredit");

    public FieldSpec byKey(String key) {
        return BY_KEY.get(key);
    }

    public List<String> requiredFor(ProductType product) {
        if (product == null) {
            return List.of();
        }
        if (product == ProductType.LEASING_PROFESSIONNEL) {
            return LEASING_PRO_REQUIRED;
        }
        List<String> required = new ArrayList<>(BASE_REQUIRED);
        if (product == ProductType.CREDIT_AUTO || product == ProductType.CREDIT_AUTO_LOA) {
            required.addAll(VEHICLE_REQUIRED);
        }
        if (product == ProductType.REGROUPEMENT_CREDITS) {
            // Le montant à racheter répond déjà à la question "autres crédits en cours".
            required.remove("autresCredits");
            required.add("montantARacheter");
        }
        return required;
    }

    /** Liste des justificatifs à préparer selon le profil emprunteur (cf. section 10 de la base de connaissances). */
    public List<String> documentsFor(String categoriePro, ProductType product) {
        String category = TextUtil.normalizeForSearch(categoriePro == null ? "" : categoriePro);
        List<String> documents = new ArrayList<>();
        documents.add("Copie de la CIN (recto/verso) en cours de validité");
        documents.add("Justificatif de domicile de moins de 3 mois");
        documents.add("RIB ou spécimen de chèque");
        if (category.contains("fonction")) {
            documents.add("Attestation de travail récente (moins de 3 mois)");
            documents.add("3 derniers bulletins de paie");
            documents.add("Attestation de salaire ou état d'engagement");
        } else if (category.contains("retrait")) {
            documents.add("Attestation de pension de retraite");
            documents.add("3 derniers relevés bancaires");
        } else if (category.contains("independ") || category.contains("liberal")
                || category.contains("commer") || category.contains("artisan")) {
            documents.add("Registre de commerce ou attestation d'inscription à la taxe professionnelle");
            documents.add("Dernière déclaration fiscale ou justificatifs de revenus");
            documents.add("6 derniers relevés bancaires");
        } else {
            documents.add("Attestation de travail récente (moins de 3 mois)");
            documents.add("3 derniers bulletins de paie");
            documents.add("3 derniers relevés bancaires");
        }
        if (product == ProductType.CREDIT_AUTO || product == ProductType.CREDIT_AUTO_LOA) {
            documents.add("Facture pro forma ou devis du véhicule");
            documents.add("Carte grise (pour un véhicule d'occasion)");
        }
        if (product == ProductType.LEASING_PROFESSIONNEL) {
            documents.add("Statuts de la société et registre de commerce");
            documents.add("Bilans des 2 derniers exercices");
            documents.add("Devis ou facture pro forma du matériel à financer");
        }
        return documents;
    }
}
