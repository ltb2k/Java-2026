package vn.edu.mushroom.iot;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import vn.edu.mushroom.config.JwtAuthFilter.UserPrincipal;
import vn.edu.mushroom.repository.RentalRepository;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;

@Component
@RequiredArgsConstructor
public class IotStream extends TextWebSocketHandler {
    private record Ticket(UserPrincipal principal, Instant expires) {}
    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final RentalRepository rentals;

    public String issue(UserPrincipal principal) {
        String token = UUID.randomUUID().toString();
        tickets.put(token, new Ticket(principal, Instant.now().plusSeconds(30)));
        return token;
    }

    public UserPrincipal redeem(String token) {
        Ticket ticket = token == null ? null : tickets.remove(token);
        return ticket != null && ticket.expires().isAfter(Instant.now()) ? ticket.principal() : null;
    }

    @Scheduled(fixedDelay = 30000)
    public void expireTickets() {
        tickets.entrySet().removeIf(e -> e.getValue().expires().isBefore(Instant.now()));
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if (!(session.getAttributes().get("principal") instanceof UserPrincipal)) {
            session.close(CloseStatus.POLICY_VIOLATION); return;
        }
        sessions.put(session.getId(), session);
        session.sendMessage(new TextMessage("{\"type\":\"refresh\"}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
    }

    @TransactionalEventListener
    public void changed(IotChanged event) {
        for (WebSocketSession session : sessions.values()) {
            UserPrincipal p = (UserPrincipal) session.getAttributes().get("principal");
            boolean staff = "ADMIN".equals(p.role()) || "OPERATOR".equals(p.role());
            boolean allowed = staff || ("CUSTOMER".equals(p.role()) && event.roomId() != null
                    && rentals.hasCustomerActiveLeaseInRoom(p.id(), event.roomId()));
            if (!allowed) continue;
            try {
                synchronized (session) {
                    if (session.isOpen()) session.sendMessage(new TextMessage("{\"type\":\"refresh\"}"));
                }
            } catch (Exception e) {
                sessions.remove(session.getId());
                try { session.close(); } catch (Exception ignored) { }
            }
        }
    }
}
