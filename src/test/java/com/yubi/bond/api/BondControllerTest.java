package com.yubi.bond.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class BondControllerTest {
    @Autowired MockMvc mvc;

    private static final String TERMS = """
        "terms":{"faceValue":100,"couponRate":0.06,"frequency":2,"issueDate":"2020-01-15",
                 "maturityDate":"2025-01-15","dayCount":"THIRTY_360","businessDayConvention":"NONE"}""";

    @Test void pricesAParBond() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                .content("{" + TERMS + ",\"settlement\":\"2022-07-15\",\"yield\":0.06}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cleanPrice").value(100.0));
    }

    @Test void rejectsSettlementAfterMaturityWith400() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                .content("{" + TERMS + ",\"settlement\":\"2026-01-01\",\"yield\":0.06}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").exists());
    }

    @Test void rejectsMalformedTermSheetWith400() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                .content("{\"terms\":{\"faceValue\":-5,\"couponRate\":0.06,\"frequency\":2,"
                       + "\"issueDate\":\"2020-01-15\",\"maturityDate\":\"2025-01-15\"},"
                       + "\"settlement\":\"2022-07-15\",\"yield\":0.06}"))
            .andExpect(status().isBadRequest());
    }

    @Test void batchReportsPerItemErrorsInPlace() throws Exception {
        String ok = "{\"id\":\"a\"," + TERMS + ",\"settlement\":\"2022-07-15\",\"yield\":0.06}";
        String bad = "{\"id\":\"b\"," + TERMS + ",\"settlement\":\"2022-07-15\"}";
        mvc.perform(post("/api/v1/price/batch").contentType(MediaType.APPLICATION_JSON)
                .content("[" + ok + "," + bad + "]"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("a"))
            .andExpect(jsonPath("$[1].error").exists());
    }
}
