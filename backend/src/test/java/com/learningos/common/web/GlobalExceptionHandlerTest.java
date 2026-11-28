package com.learningos.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.FaultyController.class)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.FaultyController.class})
class GlobalExceptionHandlerTest {

    @RestController
    @RequestMapping("/test/errors")
    static class FaultyController {

        @GetMapping("/illegal-arg")
        void illegalArgument() {
            throw new IllegalArgumentException("secret internal detail: userId=123");
        }

        @GetMapping("/optimistic-lock")
        void optimisticLock() {
            throw new OptimisticLockingFailureException("version mismatch on table tasks id=456");
        }

        @GetMapping("/duplicate-key")
        void duplicateKey() {
            throw new DuplicateKeyException("ERROR: duplicate key value violates unique constraint \"uq_users_email\"");
        }

        @GetMapping("/data-integrity")
        void dataIntegrity() {
            throw new DataIntegrityViolationException("ERROR: new row violates check constraint \"ck_tasks_inbox_no_parent\"");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void illegalArgumentReturnsGenericBadRequestWithoutLeakingMessage() throws Exception {
        mockMvc.perform(get("/test/errors/illegal-arg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Invalid request"))
                .andExpect(jsonPath("$.path").value("/test/errors/illegal-arg"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }

    @Test
    void optimisticLockReturns409ConflictWithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/test/errors/optimistic-lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value("/test/errors/optimistic-lock"))
                .andExpect(content().string(not(containsString("version mismatch"))))
                .andExpect(content().string(not(containsString("tasks"))));
    }

    @Test
    void duplicateKeyReturns409ConflictWithoutLeakingSqlOrConstraintName() throws Exception {
        mockMvc.perform(get("/test/errors/duplicate-key"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value("/test/errors/duplicate-key"))
                .andExpect(content().string(not(containsString("uq_users_email"))))
                .andExpect(content().string(not(containsString("ERROR:"))));
    }

    @Test
    void dataIntegrityViolationReturns400WithoutLeakingSqlOrConstraintName() throws Exception {
        mockMvc.perform(get("/test/errors/data-integrity"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATA_INTEGRITY_VIOLATION"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value("/test/errors/data-integrity"))
                .andExpect(content().string(not(containsString("ck_tasks_inbox_no_parent"))))
                .andExpect(content().string(not(containsString("ERROR:"))));
    }
}
