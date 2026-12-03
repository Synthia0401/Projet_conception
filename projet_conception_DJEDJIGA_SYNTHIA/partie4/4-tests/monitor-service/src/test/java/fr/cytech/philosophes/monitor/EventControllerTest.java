package fr.cytech.philosophes.monitor;

import fr.cytech.philosophes.monitor.api.EventController;
import fr.cytech.philosophes.monitor.service.EventStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Partie 4.1 – API du moniteur avec MockMvc : réception JSON des événements, historique, analyse. */
@Tag("unit")
class EventControllerTest {

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new EventController(new EventStore())).build();
    }

    private void send(int id, String type, long clock, String time, String forks) throws Exception {
        mvc.perform(post("/api/events").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"philosopherId\":" + id + ",\"type\":\"" + type + "\",\"logicalTimestamp\":" + clock
                                + ",\"physicalTime\":\"" + time + "\",\"forks\":" + forks + "}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void historyIsSortedByLamportClockWhateverTheArrivalOrder() throws Exception {
        send(0, "DONE", 3, "2026-01-01T10:00:03Z", "[0,1]");
        send(0, "HUNGRY", 1, "2026-01-01T10:00:01Z", "[]");
        send(0, "EATING", 2, "2026-01-01T10:00:02Z", "[0,1]");
        mvc.perform(get("/api/history"))
                .andExpect(jsonPath("$[0].type").value("HUNGRY"))
                .andExpect(jsonPath("$[1].type").value("EATING"))
                .andExpect(jsonPath("$[2].type").value("DONE"));
    }

    @Test
    void overlappingMealsAreReportedAsViolations() throws Exception {
        send(0, "EATING", 2, "2026-01-01T10:00:00.000Z", "[0,1]");
        send(0, "DONE", 3, "2026-01-01T10:00:00.100Z", "[0,1]");
        send(1, "EATING", 2, "2026-01-01T10:00:00.050Z", "[1,2]");
        send(1, "DONE", 3, "2026-01-01T10:00:00.200Z", "[1,2]");
        mvc.perform(get("/api/violations"))
                .andExpect(jsonPath("$[0].fork").value(1))
                .andExpect(jsonPath("$[0].overlapMs").value(50));
    }

    @Test
    void invalidEventIsRejected() throws Exception {
        mvc.perform(post("/api/events").contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"PAS_UN_TYPE\"}"))
                .andExpect(status().isBadRequest());
    }
}
