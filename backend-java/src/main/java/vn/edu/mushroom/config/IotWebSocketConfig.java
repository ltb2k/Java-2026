package vn.edu.mushroom.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.*;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;
import vn.edu.mushroom.iot.IotStream;
import java.util.Map;

@Configuration
@EnableWebSocket
public class IotWebSocketConfig implements WebSocketConfigurer {
    private final IotStream stream;
    private final String[] origins;
    public IotWebSocketConfig(IotStream stream, @Value("${app.cors.allowed-origins}") String origins) {
        this.stream = stream; this.origins = origins.split("\\s*,\\s*");
    }
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(stream, "/ws/iot").addInterceptors(new HandshakeInterceptor() {
            public boolean beforeHandshake(ServerHttpRequest req, ServerHttpResponse res,
                    WebSocketHandler handler, Map<String, Object> attrs) {
                String token = UriComponentsBuilder.fromUri(req.getURI()).build().getQueryParams().getFirst("ticket");
                var principal = stream.redeem(token);
                if (principal == null) { res.setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED); return false; }
                attrs.put("principal", principal); return true;
            }
            public void afterHandshake(ServerHttpRequest req, ServerHttpResponse res,
                    WebSocketHandler handler, Exception exception) { }
        }).setAllowedOrigins(origins);
    }
}
