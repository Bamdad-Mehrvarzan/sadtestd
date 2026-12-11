package com.example.demo.appointments.web;

import com.example.demo.appointments.domain.AppointmentAvailability;
import java.util.*;

public class AppointmentAvailabilityForm {
    private List<String> appointmentDays=new ArrayList<>();
    private List<String> appointmentTimeBands=new ArrayList<>();
    private List<String> appointmentModes=new ArrayList<>();
    public List<String> getAppointmentDays() { return appointmentDays; }
    public void setAppointmentDays(List<String> values) { appointmentDays=values == null ? new ArrayList<>() : values; }
    public List<String> getAppointmentTimeBands() { return appointmentTimeBands; }
    public void setAppointmentTimeBands(List<String> values) { appointmentTimeBands=values == null ? new ArrayList<>() : values; }
    public List<String> getAppointmentModes() { return appointmentModes; }
    public void setAppointmentModes(List<String> values) { appointmentModes=values == null ? new ArrayList<>() : values; }
    public AppointmentAvailability toAvailability() { return AppointmentAvailability.of(appointmentDays,appointmentTimeBands,appointmentModes); }
    public static Map<String,String> dayOptions() {
        var options=new LinkedHashMap<String,String>();
        for(var day:java.time.DayOfWeek.values()) options.put(day.name(),AppointmentAvailability.dayLabel(day));
        return options;
    }
    public static Map<String,String> timeBandOptions() {
        var options=new LinkedHashMap<String,String>();
        for(var band:com.example.demo.appointments.domain.AppointmentTimeBand.values()) options.put(band.name(),band.getLabel());
        return options;
    }
    public static Map<String,String> modeOptions() {
        var options=new LinkedHashMap<String,String>();
        for(var mode:com.example.demo.appointments.domain.AppointmentMode.values()) options.put(mode.name(),mode.getLabel());
        return options;
    }
}
