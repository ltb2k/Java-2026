package vn.edu.mushroom.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.edu.mushroom.config.JwtAuthFilter.UserPrincipal;
import vn.edu.mushroom.iot.IotStream;
import java.util.Map;

@RestController
@RequestMapping("/api/iot")
@RequiredArgsConstructor
public class IotController {
    private final IotStream stream;
    @PostMapping("/stream-ticket")
    public Map<String, Object> ticket(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("ticket", stream.issue(principal), "expires_in", 30);
    }
}
