package fr.cytech.philosophes.philosopher.api;

import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.token.TokenProtocolService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

/** Partie 3.3 : points d'entrée des messages entre philosophes. */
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

    @PostMapping("/transfer")
    public ResponseEntity<Void> transfer(@RequestBody TokenTransfer transfer) {
        protocol.onToken(transfer);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/held")
    public Set<Integer> held() {
        return protocol.heldTokens();
    }
}
