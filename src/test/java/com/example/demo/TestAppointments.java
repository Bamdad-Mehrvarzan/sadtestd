package com.example.demo;

import com.example.demo.appointments.domain.*;
import com.example.demo.requests.domain.ServiceRequest;

public final class TestAppointments {
    private TestAppointments() {}
    public static void confirm(ServiceRequest request) {
        request.confirmAppointment(new Appointment(request.getAssignedProviderOptId(),AppointmentMode.IN_SEDE,
                Appointment.now().plusDays(2),null,null,"Via di prova 10, Napoli",null));
    }
}
