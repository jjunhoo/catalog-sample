package com.example.catalog.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.catalog.service.CatalogPipelineService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductIngestController.class)
class ProductIngestControllerValidationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CatalogPipelineService pipelineService;

    @Test
    void ingest_withoutCategory_returnsBadRequest() throws Exception {
        String payload = """
                {
                  "productId": "W1",
                  "productName": "삼다수 2L 6개",
                  "brand": "삼다수"
                }
                """;

        mockMvc.perform(post("/api/products/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(pipelineService);
    }
}
