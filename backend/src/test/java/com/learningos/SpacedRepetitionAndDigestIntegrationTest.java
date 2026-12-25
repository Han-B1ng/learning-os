package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000095",
        "learningos.owner-auth.email=spaced-rep-owner@learningos.local",
        "learningos.owner-auth.display-name=Spaced Rep Owner"
})
class SpacedRepetitionAndDigestIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void autoNextReviewDateFollowsEbbinghausStreakAndResetsOnFuzzyOrRevisit() throws Exception {
        String owner = loginOwner();
        String wsId = send(HttpMethod.POST, "/api/v1/workspaces", owner,
                Map.of("name", "Spaced Repetition Lab", "keyPrefix", "srl"), 201).path("id").asText();
        String nodeId = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/nodes", owner,
                Map.of("name", "Memory Models"), 201).path("id").asText();

        LocalDate today = LocalDate.now();

        // 1st solid (prior streak 0) -> +7 days
        JsonNode r1 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid", "note", "First pass solid"), 201);
        assertThat(r1.path("nextReviewDate").asText()).isEqualTo(today.plusDays(7).toString());

        // 2nd consecutive solid (prior streak 1) -> +14 days
        JsonNode r2 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid", "note", "Second pass solid"), 201);
        assertThat(r2.path("nextReviewDate").asText()).isEqualTo(today.plusDays(14).toString());

        // 3rd consecutive solid (prior streak 2) -> +30 days
        JsonNode r3 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid", "note", "Third pass solid"), 201);
        assertThat(r3.path("nextReviewDate").asText()).isEqualTo(today.plusDays(30).toString());

        // 4th consecutive solid (prior streak 3 >= 2) -> still +30 days
        JsonNode r4 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid"), 201);
        assertThat(r4.path("nextReviewDate").asText()).isEqualTo(today.plusDays(30).toString());

        // Fuzzy resets streak and schedules +3 days
        JsonNode r5 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "fuzzy", "note", "Forgot acquire-release fence"), 201);
        assertThat(r5.path("nextReviewDate").asText()).isEqualTo(today.plusDays(3).toString());

        // Next solid after fuzzy starts fresh at +7 days
        JsonNode r6 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid"), 201);
        assertThat(r6.path("nextReviewDate").asText()).isEqualTo(today.plusDays(7).toString());

        // Revisit resets streak and schedules +1 day
        JsonNode r7 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "revisit"), 201);
        assertThat(r7.path("nextReviewDate").asText()).isEqualTo(today.plusDays(1).toString());

        // Manual override is preserved verbatim
        LocalDate customDate = today.plusDays(21);
        JsonNode r8 = send(HttpMethod.POST, "/api/v1/workspaces/" + wsId + "/reviews", owner,
                Map.of("nodeId", nodeId, "outcome", "solid", "nextReviewDate", customDate.toString()), 201);
        assertThat(r8.path("nextReviewDate").asText()).isEqualTo(customDate.toString());
    }

    @Test
    void reviewSummaryAggregatesDueQueueMasteryCycleDigestAndEnforcesRbac() throws Exception {
        String owner = loginOwner();
        Account viewer = registerUser(owner, "digest-viewer");
        Account outsider = registerUser(owner, "digest-outsider");

        String teamId = send(HttpMethod.POST, "/api/v1/teams", owner,
                Map.of("name", "Digest Team"), 201).path("id").asText();
        send(HttpMethod.POST, "/api/v1/teams/" + teamId + "/members", owner,
                Map.of("email", viewer.email(), "role", "viewer"), 201);

        String wsId = send(HttpMethod.POST, "/api/v1/workspaces", owner,
                Map.of("name", "Digest Workspace", "keyPrefix", "dgw", "teamId", teamId), 201).path("id").asText();
        String base = "/api/v1/workspaces/" + wsId;

        String nodeOverdue = send(HttpMethod.POST, base + "/nodes", owner,
                Map.of("name", "Paxos Proof"), 201).path("id").asText();
        String nodeFuture = send(HttpMethod.POST, base + "/nodes", owner,
                Map.of("name", "LSM Tree"), 201).path("id").asText();
        String taskDueToday = send(HttpMethod.POST, base + "/tasks", owner,
                Map.of("nodeId", nodeOverdue, "title", "Explain Prepare/Promise"), 201).path("id").asText();

        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        // Node 1: solid earlier, then overdue fuzzy
        send(HttpMethod.POST, base + "/reviews", owner,
                Map.of("nodeId", nodeOverdue, "outcome", "solid", "nextReviewDate", yesterday.minusDays(5).toString()), 201);
        send(HttpMethod.POST, base + "/reviews", owner,
                Map.of("nodeId", nodeOverdue, "outcome", "fuzzy", "note", "Re-check acceptor quorum", "nextReviewDate", yesterday.toString()), 201);

        // Task 1: due today with revisit
        send(HttpMethod.POST, base + "/reviews", owner,
                Map.of("taskId", taskDueToday, "outcome", "revisit", "note", "Draw timeline", "nextReviewDate", today.toString()), 201);

        // Node 2: solid & scheduled in the future (not in dueQueue)
        send(HttpMethod.POST, base + "/reviews", owner,
                Map.of("nodeId", nodeFuture, "outcome", "solid"), 201);

        // Cycles: 1 completed, 1 active
        String completedCycleId = send(HttpMethod.POST, base + "/cycles", owner, Map.of(
                "name", "Sprint Alpha",
                "startDate", today.minusDays(14).toString(),
                "endDate", today.minusDays(1).toString(),
                "status", "completed"
        ), 201).path("id").asText();
        send(HttpMethod.POST, base + "/cycles", owner, Map.of(
                "name", "Sprint Beta",
                "startDate", today.toString(),
                "endDate", today.plusDays(14).toString(),
                "status", "active"
        ), 201);

        // Milestones: 1 completed, 1 open
        JsonNode m1 = send(HttpMethod.POST, base + "/milestones", owner, Map.of(
                "name", "Milestone 1",
                "targetDate", today.plusDays(7).toString()
        ), 201);
        send(HttpMethod.PATCH, base + "/milestones/" + m1.path("id").asText(), owner, Map.of(
                "version", m1.path("version").asLong(),
                "completed", true
        ), 200);
        send(HttpMethod.POST, base + "/milestones", owner, Map.of(
                "name", "Milestone 2",
                "targetDate", today.plusDays(21).toString()
        ), 201);

        // VIEWER can read /planning/review-summary
        JsonNode summary = send(HttpMethod.GET, base + "/planning/review-summary", viewer.token(), null, 200);

        assertThat(summary.path("overdueCount").asInt()).isEqualTo(1);
        assertThat(summary.path("dueTodayCount").asInt()).isEqualTo(1);
        assertThat(summary.path("reviewedLast7Days").asInt()).isEqualTo(4);
        assertThat(summary.path("reviewedLast30Days").asInt()).isEqualTo(4);

        JsonNode mastery = summary.path("masteryBreakdown");
        assertThat(mastery.path("solidCount").asInt()).isEqualTo(1);
        assertThat(mastery.path("fuzzyCount").asInt()).isEqualTo(1);
        assertThat(mastery.path("revisitCount").asInt()).isEqualTo(1);
        assertThat(mastery.path("totalCount").asInt()).isEqualTo(3);

        JsonNode dueQueue = summary.path("dueQueue");
        assertThat(dueQueue).hasSize(2);
        // Overdue node comes first
        assertThat(dueQueue.get(0).path("targetType").asText()).isEqualTo("node");
        assertThat(dueQueue.get(0).path("nodeId").asText()).isEqualTo(nodeOverdue);
        assertThat(dueQueue.get(0).path("nodeName").asText()).isEqualTo("Paxos Proof");
        assertThat(dueQueue.get(0).path("overdue").asBoolean()).isTrue();
        assertThat(dueQueue.get(0).path("lastOutcome").asText()).isEqualTo("fuzzy");
        assertThat(dueQueue.get(0).path("solidStreak").asInt()).isEqualTo(0);
        assertThat(dueQueue.get(0).path("recommendedNextDays").asInt()).isEqualTo(7);

        // Due-today task comes second
        assertThat(dueQueue.get(1).path("targetType").asText()).isEqualTo("task");
        assertThat(dueQueue.get(1).path("taskId").asText()).isEqualTo(taskDueToday);
        assertThat(dueQueue.get(1).path("taskTitle").asText()).isEqualTo("Explain Prepare/Promise");
        assertThat(dueQueue.get(1).path("overdue").asBoolean()).isFalse();
        assertThat(dueQueue.get(1).path("lastOutcome").asText()).isEqualTo("revisit");

        JsonNode digest = summary.path("cycleDigest");
        assertThat(digest.path("totalCycles").asInt()).isEqualTo(2);
        assertThat(digest.path("completedCycles").asInt()).isEqualTo(1);
        assertThat(digest.path("activeCycles").asInt()).isEqualTo(1);
        assertThat(digest.path("totalMilestones").asInt()).isEqualTo(2);
        assertThat(digest.path("completedMilestones").asInt()).isEqualTo(1);
        assertThat(digest.path("recentCompletedCycles")).hasSize(1);
        assertThat(digest.path("recentCompletedCycles").get(0).path("id").asText()).isEqualTo(completedCycleId);

        // Non-member outsider gets 404
        send(HttpMethod.GET, base + "/planning/review-summary", outsider.token(), null, 404);
    }

    private String loginOwner() throws Exception {
        return send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", "spaced-rep-owner@learningos.local", "password", "learningos-test-pass"), 200)
                .path("accessToken").asText();
    }

    private Account registerUser(String ownerToken, String name) throws Exception {
        String invite = send(HttpMethod.POST, "/api/v1/admin/invites", ownerToken,
                Map.of("note", name, "maxUses", 1, "expiresInHours", 24), 201).path("code").asText();
        String email = name + "@learningos.local";
        JsonNode auth = send(HttpMethod.POST, "/api/v1/auth/register", null,
                Map.of("email", email, "displayName", name, "password", "Spaced-Rep-Test1!", "inviteCode", invite), 201);
        return new Account(email, auth.at("/session/user/id").asText(), auth.path("accessToken").asText());
    }

    private JsonNode send(HttpMethod method, String path, String token, Object payload, int expected) throws Exception {
        var req = request(method, path);
        if (token != null) {
            req.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (payload != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(payload));
        }
        byte[] body = mvc.perform(req).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsByteArray();
        return body.length == 0 ? json.createObjectNode() : json.readTree(body);
    }

    private record Account(String email, String id, String token) {
    }
}
