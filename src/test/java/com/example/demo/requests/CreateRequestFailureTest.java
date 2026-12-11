package com.example.demo.requests;

import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.web.CreateRequestForm;
import com.example.demo.requests.web.RequestController;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CreateRequestFailureTest {
    @Test
    void databaseFailureRedirectsToListWithoutLeakingSqlOrRepostingOnRefresh() {
        var service = mock(RequestService.class);
        when(service.createRequest(eq("OPT-1"), eq("MIS-01"), eq("Note"), eq("SINGOLO"), eq(1), isNull(), any(), eq("3331234567"), isNull()))
                .thenThrow(new DataIntegrityViolationException("SQL private record PRIMARY KEY 71"));
        var controller = new RequestController(service, null, null, null, null, null);
        var form = new CreateRequestForm();
        form.setAssistedPhone("3331234567"); form.setOptId("OPT-1"); form.setMeasureCode("MIS-01"); form.setDescription("Note");
        var feedback = new RedirectAttributesModelMap();
        assertEquals("redirect:/requests", controller.createRequest(form, mock(BindingResult.class), new ExtendedModelMap(), feedback));
        String message = feedback.getFlashAttributes().get("errorMessage").toString();
        assertTrue(message.contains("Controlla l'elenco"));
        assertFalse(message.contains("private record"));
        verify(service, times(1)).createRequest(eq("OPT-1"), eq("MIS-01"), eq("Note"), eq("SINGOLO"), eq(1), isNull(), any(), eq("3331234567"), isNull());
    }
}
