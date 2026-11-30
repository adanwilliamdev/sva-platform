package com.sva;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Fluxo ponta a ponta com PostgreSQL e Redis reais (Testcontainers; precisa de Docker). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private String register(String username, String type) throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s@t.com","username":"%s","full_name":"Teste","password":"123456","user_type":"%s"}
                """.formatted(username, username, type))).andExpect(status().isOk());
        String body = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"123456\"}".formatted(username)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(body).get("access_token").asText();
    }

    @Test
    void authJobsAndApplicationFlow() throws Exception {
        String rec = register("rec1", "recruiter");
        String cand = register("cand1", "candidate");

        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Not authenticated"));
        mvc.perform(get("/auth/me").header("Authorization", rec)).andExpect(status().isOk())
                .andExpect(jsonPath("$.user_type").value("recruiter"));

        mvc.perform(post("/jobs/").header("Authorization", cand).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Dev\",\"company\":\"X\",\"description\":\"Java\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only recruiters can post jobs"));

        String jobBody = mvc.perform(post("/jobs/").header("Authorization", rec).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Dev Java\",\"company\":\"X\",\"description\":\"Java e Spring\",\"skills_required\":\"[\\\"Java\\\"]\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.is_active").value(true))
                .andReturn().getResponse().getContentAsString();
        JsonNode job = mapper.readTree(jobBody);

        String resumeBody = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/resumes/")
                        .param("title", "CV").param("skills", "[\"Java\"]").header("Authorization", cand))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int resumeId = mapper.readTree(resumeBody).get("id").asInt();

        String apply = "{\"job_id\":%d,\"resume_id\":%d}".formatted(job.get("id").asInt(), resumeId);
        mvc.perform(post("/applications/").header("Authorization", cand).contentType(MediaType.APPLICATION_JSON).content(apply))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("pending"));
        mvc.perform(post("/applications/").header("Authorization", cand).contentType(MediaType.APPLICATION_JSON).content(apply))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Already applied"));

        mvc.perform(get("/analytics/recruiter").header("Authorization", rec)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total_applications").value(1));
        mvc.perform(get("/health/ready")).andExpect(status().isOk());
        mvc.perform(get("/nao-existe")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Not Found"));
    }
}
