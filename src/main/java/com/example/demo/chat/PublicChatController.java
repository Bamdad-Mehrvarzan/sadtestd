package com.example.demo.chat;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.util.*;
import java.util.concurrent.Semaphore;

@RestController
@RequestMapping("/api/public/chat")
public class PublicChatController {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(PublicChatController.class);
    private final GroqChatService chat;
    private final Semaphore capacity=new Semaphore(3);
    public PublicChatController(GroqChatService chat) { this.chat=chat; }
    public record Question(@NotBlank @Size(max=800) String message) {}
    public record Reply(String reply, boolean available) {}
    private static final class Conversation {
        final List<Map<String,String>> history=new ArrayList<>();
        long nextRequest; int turns;
    }
    @PostMapping
    public ResponseEntity<Reply> ask(@Valid @RequestBody Question question, HttpSession session) {
        if(!chat.configured())return ResponseEntity.ok(new Reply("L'assistente AI non è ancora attivo. Puoi consultare la mappa per cercare una OPT oppure leggere Come funziona. Non serve un account per esplorare la rete.",false));
        Conversation conversation;
        synchronized(session) {
            conversation=(Conversation)session.getAttribute("picusChat");
            if(conversation==null){conversation=new Conversation();session.setAttribute("picusChat",conversation);}
        }
        synchronized(conversation) {
            long now=System.currentTimeMillis();
            if(now<conversation.nextRequest || conversation.turns>=30)return ResponseEntity.status(429).body(new Reply("Hai raggiunto il limite di questa conversazione. Riprova più tardi o consulta la mappa e le informazioni della pagina.",false));
            if(!capacity.tryAcquire())return ResponseEntity.status(429).body(new Reply("L'assistente è occupato. Riprova tra qualche secondo.",false));
            conversation.nextRequest=now+3000;conversation.turns++;
            try {
                String answer=chat.answer(List.copyOf(conversation.history),question.message().trim());
                conversation.history.add(Map.of("role","user","content",question.message().trim()));
                conversation.history.add(Map.of("role","assistant","content",answer));
                while(conversation.history.size()>8)conversation.history.subList(0,2).clear();
                return ResponseEntity.ok(new Reply(answer,true));
            } catch(org.springframework.web.client.RestClientResponseException e) {
                int status=e.getStatusCode().value();
                // Never log the response body, exception message, headers, key or conversation.
                log.warn("PICUS chat: Groq HTTP {}",status);
                String message=switch(status) {
                    case 401 -> "Groq non ha autorizzato la richiesta. Il referente deve verificare la configurazione dell'assistente.";
                    case 403,404 -> "Il modello AI configurato non è disponibile per questo account Groq. Il referente deve selezionare un modello abilitato.";
                    case 400,422 -> "Groq non accetta i parametri della richiesta per il modello configurato. Il referente deve verificare modello e parametri.";
                    case 429 -> "Il servizio AI ha raggiunto il limite di utilizzo. Riprova più tardi.";
                    default -> "Il servizio AI è temporaneamente indisponibile. Riprova più tardi o consulta la mappa.";
                };
                return ResponseEntity.status(status==429 ? 429 : 503).body(new Reply(message,false));
            } catch(org.springframework.web.client.ResourceAccessException e) {
                log.warn("PICUS chat: connessione a Groq non riuscita o tempo di attesa superato");
                return ResponseEntity.status(503).body(new Reply("La connessione al servizio AI non è riuscita o ha impiegato troppo tempo. Riprova tra poco.",false));
            } catch(Exception e) {
                log.warn("PICUS chat: risposta non gestita ({})",e.getClass().getSimpleName());
                return ResponseEntity.status(503).body(new Reply("L'assistente non è disponibile in questo momento. Puoi usare la mappa o riprovare più tardi.",false));
            } finally {capacity.release();}
        }
    }
}
