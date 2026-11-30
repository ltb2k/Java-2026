package vn.edu.mushroom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.mushroom.config.JwtService;
import vn.edu.mushroom.entity.*;
import vn.edu.mushroom.entity.enums.*;
import vn.edu.mushroom.repository.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CustomerAccessTest {
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired TrayRepository trays;
    @Autowired RentalRepository rentals;
    @Autowired HarvestRepository harvests;
    private String ownerToken;
    private String otherToken;
    private Room room;
    private Tray tray;
    private Harvest harvest;

    @BeforeEach
    void setUp() {
        User owner = users.save(User.builder().fullName("Owner").email("owner-access@test.local")
                .passwordHash("unused").role(Role.CUSTOMER).build());
        User other = users.save(User.builder().fullName("Other").email("other-access@test.local")
                .passwordHash("unused").role(Role.CUSTOMER).build());
        ownerToken = "Bearer " + jwt.generateAccessToken(owner);
        otherToken = "Bearer " + jwt.generateAccessToken(other);
        room = rooms.save(Room.builder().name("Access test").build());
        tray = trays.save(Tray.builder().code("ACCESS-TRAY").room(room).build());
        Rental rental = Rental.builder().customer(owner).status(RentalStatus.ACTIVE).build();
        // Exercise the many-to-many path without the legacy primaryTray field.
        rental.getAssignedTrays().add(tray);
        rentals.saveAndFlush(rental);
        harvest = harvests.save(Harvest.builder().tray(tray).build());
    }

    @Test
    void otherCustomerCannotReadTrayLogsOrHarvest() throws Exception {
        for (String path : new String[]{"/api/trays/" + tray.getId(),
                "/api/trays/" + tray.getId() + "/growth-logs", "/api/harvests/" + harvest.getId()}) {
            mvc.perform(get(path).header("Authorization", otherToken)).andExpect(status().isForbidden());
        }
    }

    @Test
    void ownerCanReadTrayLogsHarvestAndRoomSensors() throws Exception {
        for (String path : new String[]{"/api/trays/" + tray.getId(),
                "/api/trays/" + tray.getId() + "/growth-logs", "/api/harvests/" + harvest.getId(),
                "/api/sensors/latest?room_id=" + room.getId(), "/api/sensors/history?room_id=" + room.getId()}) {
            mvc.perform(get(path).header("Authorization", ownerToken)).andExpect(status().isOk());
        }
    }

    @Test
    void customerCannotReadGlobalOrOtherRoomSensors() throws Exception {
        for (String path : new String[]{"/api/sensors/latest", "/api/sensors/history",
                "/api/sensors/latest?room_id=" + room.getId(), "/api/sensors/history?room_id=" + room.getId(),
                "/api/dashboard/summary"}) {
            mvc.perform(get(path).header("Authorization", otherToken)).andExpect(status().isForbidden());
        }
    }

    @Test
    void publicRegistrationAlwaysCreatesCustomer() throws Exception {
        for (String role : new String[]{"ADMIN", "OPERATOR"}) {
            mvc.perform(post("/api/auth/register").contentType("application/json")
                    .content("{\"full_name\":\"Public user\",\"email\":\"register-" + role +
                            "@test.local\",\"password\":\"Password123!\",\"role\":\"" + role + "\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("CUSTOMER"));
        }
    }
}
