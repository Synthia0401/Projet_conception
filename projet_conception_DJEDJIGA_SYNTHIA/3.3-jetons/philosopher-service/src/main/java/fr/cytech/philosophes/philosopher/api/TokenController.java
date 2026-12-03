package fr.cytech.philosophes.philosopher.api;

import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.token.TokenProtocolService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

/** Partie 3.3 : réception des messages du protocole par jetons. */
@RestController
@RequestMapping("/api/token")
public class TokenController {

    private final TokenProtocolService protocol;

    public TokenController(TokenProtocolService protocol) {
        this.protocol = protocol;
    }

    @PostMapping("/request")
    public ResponseEntity<Void> request(@RequestBody TokenRequest request) {
        protocol.onRequest(request);
        return ResponseEntity.accepted().build();
    }

    /** 202 si accepté OU doublon (dans les deux cas l'émetteur peut arrêter de renvoyer), 400 si mauvais destinataire. */
    @PostMapping("/transfer")
    public ResponseEntity<Void> transfer(@RequestBody TokenTransfer transfer) {
        protocol.onToken(transfer);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/done")
    public ResponseEntity<Void> done(@RequestBody TokenDone done) {
        protocol.onDone(done);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/held")
    public Set<Integer> held() {
        return protocol.heldTokens();
    }

    /** Jetons, transferts en cours, files de demandes, statistiques de messages. */
    @GetMapping("/state")
    public Map<String, Object> state() {
        return protocol.state();
    }
}
