package com.addavidia.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

class ApiExceptionHandlerTest {
    @RestController
    static class Failures {
        @GetMapping("/invalid")
        void invalid() {
            throw new InvalidInputException();
        }

        @GetMapping("/missing")
        void missing() {
            throw new ResourceNotFoundException();
        }

        @GetMapping("/stale")
        void stale() {
            throw new StaleVersionException();
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ResourceConflictException();
        }
    }

    @Test
    void mapsServiceFailuresToHttpStatusCodes() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new Failures())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mvc.perform(get("/invalid")).andExpect(status().isBadRequest());
        mvc.perform(get("/missing")).andExpect(status().isNotFound());
        var response = mvc.perform(get("/stale"))
                .andExpect(status().isConflict())
                .andReturn()
                .getResponse();
        var problem = new JsonMapper().readTree(response.getContentAsString());
        assertEquals("staleVersion", problem.path("code").asString());
        mvc.perform(get("/conflict")).andExpect(status().isConflict());
    }
}
