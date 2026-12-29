package backend.repository;

import backend.model.CalendarEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// Repository for accessing CalendarEvent records in the database
// Every query takes the workspace ID, so one demo session can never reach
// another session's records. Do not use the inherited unscoped methods
// (findAll, findById, deleteById) for visitor data
public interface CalendarEventRepository extends JpaRepository<CalendarEvent, Long> {

    // Spring Data JPA derives the query from the method name:
    // finds the workspace's calendar events whose eventDate matches the given date
    List<CalendarEvent> findByWorkspaceIdAndEventDate(Long workspaceId, LocalDate eventDate);

    List<CalendarEvent> findAllByWorkspaceId(Long workspaceId);

    Optional<CalendarEvent> findByIdAndWorkspaceId(Long id, Long workspaceId);
}
