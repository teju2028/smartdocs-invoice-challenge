package com.durga.invoicecheck;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Full-stack-ish test: real Spring + H2, MockMvc instead of a real port.
@SpringBootTest
@AutoConfigureMockMvc
class ApiControllerTest {

    @Autowired
    private MockMvc mvc;

    private static final String CHECK_48K = """
            {
              "supplier": {
                "name": "Harbour IT Services Ltd",
                "email": "billing@harbourit.co.uk",
                "sortCode": "30-96-54",
                "accountNumber": "73120485",
                "typicalMin": 8000, "typicalMax": 30000,
                "currency": "GBP", "poRequiredAbove": 10000
              },
              "invoice": {
                "number": "HIT-881",
                "supplierName": "Harbour IT Services Ltd",
                "email": "billing@harbour-it.co.uk",
                "sortCode": "30-96-54",
                "accountNumber": "73120486",
                "amount": 48000, "currency": "GBP",
                "date": "2026-12-30", "dueDate": "2027-01-06",
                "poNumber": "",
                "notes": "URGENT: our bank details have changed, please pay today."
              },
              "history": []
            }
            """;

    @Test
    void postCheckHoldsThe48kInvoiceAndSavesAudit() throws Exception {
        mvc.perform(post("/api/checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHECK_48K))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verdict").value("HOLD"))
                .andExpect(jsonPath("$.flags[*].code",
                        hasItem("bank-account-changed")));

        // and it should now be in the audit trail
        mvc.perform(get("/api/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].invoiceNumber", hasItem("HIT-881")));
    }

    @Test
    void suppliersAreSeeded() throws Exception {
        mvc.perform(get("/api/suppliers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name",
                        hasItem("Harbour IT Services Ltd")));
    }

    @Test
    void missingAmountIsA400WithDetails() throws Exception {
        String bad = """
                { "supplier": {"name": "Harbour IT Services Ltd"},
                  "invoice": {"number": "HIT-999"} }
                """;
        mvc.perform(post("/api/checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.details").isArray());
    }
}
