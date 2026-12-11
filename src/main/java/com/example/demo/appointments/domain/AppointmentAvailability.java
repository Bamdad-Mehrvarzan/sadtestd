package com.example.demo.appointments.domain;

import jakarta.persistence.Embeddable;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Independent, multiple-choice days, time bands and modes. Empty means to be agreed. */
@Embeddable
public class AppointmentAvailability {
    private String daysCsv;
    private String timeBandsCsv;
    private String modesCsv;
    protected AppointmentAvailability() {}
    private AppointmentAvailability(List<DayOfWeek> days, List<AppointmentTimeBand> bands, List<AppointmentMode> modes) {
        daysCsv=csv(days);timeBandsCsv=csv(bands);modesCsv=csv(modes);
    }
    public static AppointmentAvailability empty() { return new AppointmentAvailability(List.of(),List.of(),List.of()); }
    public static AppointmentAvailability of(List<String> days, List<String> bands, List<String> modes) {
        return new AppointmentAvailability(parse(days,DayOfWeek.class,"giorni"),
                parse(bands,AppointmentTimeBand.class,"fasce orarie"),parse(modes,AppointmentMode.class,"modalità"));
    }
    private static <E extends Enum<E>> List<E> parse(List<String> values,Class<E> type,String label) {
        var result=EnumSet.noneOf(type);
        if(values!=null) for(String value:values) {
            try { result.add(Enum.valueOf(type,value == null ? "" : value)); }
            catch(IllegalArgumentException e) { throw new IllegalArgumentException("Selezione non valida per "+label+" dell'appuntamento."); }
        }
        return List.copyOf(result);
    }
    private static String csv(List<? extends Enum<?>> values) { return values.stream().map(Enum::name).collect(Collectors.joining(",")); }
    private static List<String> values(String csv) { return csv == null || csv.isBlank() ? List.of() : List.of(csv.split(",")); }
    public List<DayOfWeek> getDays() { return parse(values(daysCsv),DayOfWeek.class,"giorni"); }
    public List<AppointmentTimeBand> getTimeBands() { return parse(values(timeBandsCsv),AppointmentTimeBand.class,"fasce orarie"); }
    public List<AppointmentMode> getModes() { return parse(values(modesCsv),AppointmentMode.class,"modalità"); }
    public boolean isUnspecified() { return getDays().isEmpty() && getTimeBands().isEmpty() && getModes().isEmpty(); }
    private static <E> String label(List<E> values,Function<E,String> format) {
        return values.isEmpty() ? "Da concordare" : values.stream().map(format).collect(Collectors.joining(", "));
    }
    public String getDaysLabel() { return label(getDays(),AppointmentAvailability::dayLabel); }
    public String getTimeBandsLabel() { return label(getTimeBands(),AppointmentTimeBand::getLabel); }
    public String getModesLabel() { return label(getModes(),AppointmentMode::getLabel); }
    public String getSummary() { return "Giorni: "+getDaysLabel()+". Fasce orarie: "+getTimeBandsLabel()+". Modalità: "+getModesLabel()+"."; }
    public static String dayLabel(DayOfWeek day) {
        String value=day.getDisplayName(TextStyle.FULL,Locale.ITALIAN);
        return value.substring(0,1).toUpperCase(Locale.ITALIAN)+value.substring(1);
    }
    private static <E> List<E> overlap(List<E> first,List<E> second) {
        if(first.isEmpty()) return second;
        if(second.isEmpty()) return first;
        return first.stream().filter(second::contains).toList();
    }
    private static <E> boolean conflict(List<E> first,List<E> second) {
        return !first.isEmpty() && !second.isEmpty() && Collections.disjoint(first,second);
    }
    public AppointmentAvailability commonWith(AppointmentAvailability other) {
        return new AppointmentAvailability(overlap(getDays(),other.getDays()),overlap(getTimeBands(),other.getTimeBands()),overlap(getModes(),other.getModes()));
    }
    public boolean conflictsWith(AppointmentAvailability other) {
        return conflict(getDays(),other.getDays()) || conflict(getTimeBands(),other.getTimeBands()) || conflict(getModes(),other.getModes());
    }
}
