package com.yubi.bond.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.field").value("settlement"));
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

    @Test void maturityBeforeIssueNamesTheField() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"terms\":{\"faceValue\":100,\"couponRate\":0.06,\"frequency\":2,"
                                + "\"issueDate\":\"2025-01-15\",\"maturityDate\":\"2020-01-15\"},"
                                + "\"settlement\":\"2022-07-15\",\"yield\":0.06}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("maturityDate"));
    }

    @Test void impossibleCalendarDateIsA400NamingTheField() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                        .content("{" + TERMS + ",\"settlement\":\"2022-02-30\",\"yield\":0.06}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("settlement"));
    }

    @Test void riskEndpointReturnsDv01AndDefaultLadder() throws Exception {
        mvc.perform(post("/api/v1/risk").contentType(MediaType.APPLICATION_JSON)
                        .content("{" + TERMS + ",\"settlement\":\"2022-07-15\",\"yield\":0.06}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dv01Per100").isNumber())
                .andExpect(jsonPath("$.scenarios.length()").value(4))
                .andExpect(jsonPath("$.scenarios[0].shiftBps").value(-100));
    }

    @Test void marketPriceUsesTheLatestObservation() throws Exception {
        mvc.perform(post("/api/v1/market/price").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":\"GSEC-7.26-2033\",\"terms\":{\"faceValue\":100,\"couponRate\":0.0726,"
                                + "\"frequency\":2,\"issueDate\":\"2023-02-06\",\"maturityDate\":\"2033-02-06\","
                                + "\"dayCount\":\"THIRTY_360\"},\"settlement\":\"2024-03-12\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quote.source").value("SAMPLE-FEED"))
                .andExpect(jsonPath("$.result.cleanPrice").value(100.90122465));
    }

    @Test void marketQuotesListsQuotesAndRejectedRows() throws Exception {
        mvc.perform(get("/api/v1/market/quotes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quotes.length()").value(4))
                .andExpect(jsonPath("$.rejectedRows.length()").value(2));
    }

    @Test void unknownMarketBondIs400WithField() throws Exception {
        mvc.perform(post("/api/v1/market/price").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":\"NOPE\"," + TERMS + ",\"settlement\":\"2022-07-15\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("bondId"));
    }
}
