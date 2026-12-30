package ma.crediz.app.mail;

import java.util.List;
import java.util.stream.Collectors;
import ma.crediz.app.credit.CreditRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envoi des e-mails de confirmation (EF-17) et de notification de statut.
 * Sans configuration SMTP (variable SPRING_MAIL_HOST), les e-mails sont
 * simulés et tracés dans les logs — mécanisme de secours (exigence 7.3).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final String SIGNATURE =
            "Cordialement,\nCREDIZ — filiale de SOFAC\nTél : 0801 00 80 00 · WhatsApp : 0664 88 61 11";
    private static final String LEGAL =
            "Rappel : un crédit vous engage et doit être remboursé. "
            + "Vérifiez vos capacités de remboursement avant de vous engager.";

    private final ObjectProvider<JavaMailSender> senderProvider;
    private final String from;

    public MailService(ObjectProvider<JavaMailSender> senderProvider,
                       @Value("${spring.mail.username:}") String from) {
        this.senderProvider = senderProvider;
        this.from = from;
    }

    public void sendSubmissionEmail(String to, String clientName, CreditRequest request, List<String> documents) {
        String docsBlock = documents.stream().map(d -> "  - " + d).collect(Collectors.joining("\n"));
        StringBuilder body = new StringBuilder();
        body.append("Bonjour ").append(clientName).append(",\n\n");
        body.append("Nous confirmons la bonne réception de votre demande de crédit.\n\n");
        body.append("Référence : ").append(request.getReference()).append("\n");
        body.append("Type de crédit : ").append(request.getProduct().getLabel()).append("\n");
        body.append("Montant demandé : ").append(request.getAmount()).append(" DH\n");
        if (request.getDurationMonths() > 0) {
            body.append("Durée : ").append(request.getDurationMonths()).append(" mois\n");
        }
        body.append("\nDocuments justificatifs à préparer :\n").append(docsBlock).append("\n\n");
        body.append("Prochaines étapes : un conseiller SOFAC va étudier votre dossier et reviendra vers vous. ");
        body.append("Vous pouvez suivre l'avancement de votre demande à tout moment dans votre espace client CREDIZ.\n\n");
        body.append(LEGAL).append("\n\n").append(SIGNATURE);
        send(to, "CREDIZ — Confirmation de votre demande " + request.getReference(), body.toString());
    }

    public void sendStatusEmail(String to, String clientName, CreditRequest request, String comment) {
        StringBuilder body = new StringBuilder();
        body.append("Bonjour ").append(clientName).append(",\n\n");
        body.append("Le statut de votre demande ").append(request.getReference())
            .append(" (").append(request.getProduct().getLabel()).append(") a été mis à jour.\n\n");
        body.append("Nouveau statut : ").append(request.getStatus().getLabel()).append("\n");
        if (comment != null && !comment.isBlank()) {
            body.append("Message de votre conseiller : ").append(comment).append("\n");
        }
        body.append("\nVous pouvez consulter le détail dans votre espace client CREDIZ.\n\n");
        body.append(SIGNATURE);
        send(to, "CREDIZ — Mise à jour de votre demande " + request.getReference(), body.toString());
    }

    public void send(String to, String subject, String body) {
        JavaMailSender sender = senderProvider.getIfAvailable();
        if (sender == null) {
            log.info("[MAIL simulé — configurez SPRING_MAIL_HOST pour un envoi réel]\nÀ : {}\nSujet : {}\n{}",
                    to, subject, body);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setFrom(from == null || from.isBlank() ? "no-reply@crediz.ma" : from);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            log.info("E-mail envoyé à {} : {}", to, subject);
        } catch (Exception e) {
            log.error("Échec de l'envoi de l'e-mail à {} : {}", to, e.getMessage());
        }
    }
}
