package com.incidentcopilot.agent.core;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class IncidentStore {

    private final Map<String, Incident> incidents = new ConcurrentHashMap<>();

    public void put(Incident incident) {
        incidents.put(incident.getId(), incident);
    }

    public Incident get(String id) {
        Incident incident = incidents.get(id);
        if (incident == null) {
            throw new NoSuchElementException("incident not found: " + id);
        }
        return incident;
    }

    public List<Incident> list() {
        return incidents.values().stream()
                .sorted(Comparator.comparing(Incident::getCreatedAt).reversed())
                .toList();
    }
}
