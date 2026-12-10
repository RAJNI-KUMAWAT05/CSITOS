package com.csitos.timetable.controller;

import com.csitos.timetable.entity.Lab;
import com.csitos.timetable.repository.LabRepository;
import com.csitos.timetable.repository.TimetableEntryRepository;
import com.csitos.timetable.service.LabAllocationService;
import com.csitos.timetable.entity.TimetableEntry;
import com.csitos.classroom.repository.StudentClassAssignmentRepository;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/labs")
public class LabController {
    private final LabRepository labs;
    private final TimetableEntryRepository entries;
    private final LabAllocationService allocationService;
    private final StudentClassAssignmentRepository assignments;
    private final ZoneId zone;

    public LabController(
            LabRepository labs,
            TimetableEntryRepository entries,
            LabAllocationService allocationService,
            StudentClassAssignmentRepository assignments,
            @Value("${app.time-zone:Asia/Kolkata}") String timeZone
    ) {
        this.labs = labs;
        this.entries = entries;
        this.allocationService = allocationService;
        this.assignments = assignments;
        this.zone = ZoneId.of(timeZone);
    }

    public record LabRequest(String name, String number, String location, int capacity, String equipment, String supportedSubjects, Boolean available) {}

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) Integer minimumCapacity) {
        var now = LocalTime.now(zone);
        var today = LocalDate.now(zone).getDayOfWeek();
        var allEntries = entries.findAllByOrderByAcademicYearDescDayOfWeekAscStartTimeAsc();
        return labs.findAll().stream()
                .filter(l -> minimumCapacity == null || l.getCapacity() >= minimumCapacity)
                .map(l -> {
                    var match = allEntries.stream()
                            .filter(TimetableEntry::isPublished)
                            .filter(e -> e.getRoom().equalsIgnoreCase(l.getNumber()) || e.getRoom().equalsIgnoreCase(l.getName()))
                            .filter(e -> e.getDayOfWeek() == today)
                            .filter(e -> isOccupiedAt(e, now) || (!e.getStartTime().isBefore(now) && Duration.between(now, e.getStartTime()).toMinutes() <= 120))
                            .min(Comparator.<TimetableEntry, Integer>comparing(e -> isOccupiedAt(e, now) ? 0 : 1)
                                    .thenComparing(TimetableEntry::getStartTime));
                    String status = !l.isAvailable()
                            ? "UNAVAILABLE"
                            : match.filter(e -> isOccupiedAt(e, now)).isPresent()
                                ? "OCCUPIED"
                                : match.isPresent() ? "UPCOMING" : "FREE";
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", l.getId());
                    row.put("name", l.getName());
                    row.put("number", l.getNumber());
                    row.put("location", l.getLocation());
                    row.put("capacity", l.getCapacity());
                    row.put("equipment", l.getEquipment());
                    row.put("supportedSubjects", l.getSupportedSubjects());
                    row.put("available", l.isAvailable());
                    row.put("status", status);
                    match.ifPresent(e -> {
                        long strength = assignments.countByClassSection_IdAndAcademicYearAndActiveTrue(
                                e.getClassSection().getId(), e.getAcademicYear());
                        row.put("currentClass", e.getClassSection().getClassName());
                        row.put("subject", e.getSubject().getSubjectName());
                        row.put("startTime", e.getStartTime());
                        row.put("endTime", e.getEndTime());
                        row.put("classCapacity", strength);
                        row.put("availableCapacity", Math.max(0, l.getCapacity() - strength));
                    });
                    return row;
                }).toList();
    }

    private boolean isOccupiedAt(TimetableEntry e, LocalTime now) {
        return !e.getStartTime().isAfter(now) && e.getEndTime().isAfter(now);
    }

    @PostMapping
    public ResponseEntity<Lab> create(@RequestBody LabRequest r) {
        Lab lab = from(r, new Lab());
        if (labs.findByNumberIgnoreCase(lab.getNumber()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A lab with number " + lab.getNumber() + " already exists");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(labs.save(lab));
    }

    @PutMapping("/{id}")
    public Lab update(@PathVariable Long id, @RequestBody LabRequest r) {
        var existing = labs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lab not found"));
        Lab updated = from(r, existing);
        labs.findByNumberIgnoreCase(updated.getNumber())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "A lab with number " + updated.getNumber() + " already exists");
                });
        return labs.save(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!labs.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lab not found");
        }
        labs.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/entries/{entryId}/alternatives")
    public List<LabAllocationService.Candidate> alternatives(@PathVariable Long entryId) {
        return allocationService.alternatives(entryId);
    }

    @PostMapping("/entries/{entryId}/allocate")
    public LabAllocationService.Candidate allocate(@PathVariable Long entryId) {
        var options = allocationService.alternatives(entryId);
        var choice = options.stream()
                .filter(LabAllocationService.Candidate::suitable)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "No suitable lab is available. Review the alternatives list for constraints."));
        return allocationService.allocate(entryId, choice.id());
    }

    @PostMapping("/{labId}/allocate/{entryId}")
    public LabAllocationService.Candidate override(@PathVariable Long labId, @PathVariable Long entryId) {
        return allocationService.allocate(entryId, labId);
    }

    private Lab from(LabRequest r, Lab l) {
        if (r.name() == null || r.name().isBlank() || r.number() == null || r.number().isBlank() || r.capacity() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lab name, number, and positive capacity are required");
        }
        l.setName(r.name().trim());
        l.setNumber(r.number().trim());
        l.setLocation(Objects.requireNonNullElse(r.location(), "").trim());
        l.setCapacity(r.capacity());
        l.setEquipment(r.equipment());
        l.setSupportedSubjects(r.supportedSubjects());
        l.setAvailable(r.available() == null || r.available());
        return l;
    }
}
