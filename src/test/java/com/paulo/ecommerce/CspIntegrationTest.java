package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** P1.6: scripts só da própria loja; React empacotado em /app/vendor. */
@SpringBootTest
@AutoConfigureMockMvc
class CspIntegrationTest {
  @Autowired MockMvc mvc;

  @Test
  void scriptsOnlyFromOwnOriginAndBundleIsServed() throws Exception {
    String csp = mvc.perform(get("/termos")).andExpect(status().isOk())
        .andReturn().getResponse().getHeader("Content-Security-Policy");
    assertNotNull(csp);
    assertTrue(csp.contains("script-src 'self';"), csp);
    assertFalse(csp.contains("esm.sh"), csp);
    String scriptSrc = csp.substring(csp.indexOf("script-src"), csp.indexOf(';', csp.indexOf("script-src")));
    assertFalse(scriptSrc.contains("unsafe-inline"), csp);

    mvc.perform(get("/app/vendor/react-bundle.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("createElement")));
    mvc.perform(get("/app/main.js"))
        .andExpect(content().string(Matchers.not(Matchers.containsString("https://esm.sh"))));
  }
}
