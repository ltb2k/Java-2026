package vn.edu.mushroom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.mushroom.dto.request.LoginRequest;
import vn.edu.mushroom.entity.User;
import vn.edu.mushroom.entity.enums.Role;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.repository.UserRepository;
import vn.edu.mushroom.service.AuthService;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class LoginLockoutTest {
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired AuthService auth;

    @Test
    void failedAttemptsPersistAcrossSeparateLoginTransactions() {
        User user = users.save(User.builder().fullName("Lockout test").email("lockout@test.local")
                .passwordHash(encoder.encode("Correct123!")).role(Role.CUSTOMER).build());
        try {
            LoginRequest request = new LoginRequest();
            request.setEmail(user.getEmail());
            request.setPassword("Wrong123!");
            for (int attempt = 1; attempt <= 5; attempt++) {
                assertThatThrownBy(() -> auth.login(request)).isInstanceOf(AppException.class);
                assertThat(users.findById(user.getId()).orElseThrow().getFailedLoginAttempts()).isEqualTo(attempt);
            }
            assertThat(users.findById(user.getId()).orElseThrow().getLockedUntil()).isNotNull();
            request.setPassword("Correct123!");
            assertThatThrownBy(() -> auth.login(request)).isInstanceOfSatisfying(AppException.class,
                    error -> assertThat(error.getStatus().value()).isEqualTo(423));
        } finally {
            users.deleteById(user.getId());
        }
    }
}
