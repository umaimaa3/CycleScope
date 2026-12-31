package backend.scenario;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

// Copies scenario templates into workspaces
//
// Uses SQL instead of entities, because each copy is a single INSERT ... SELECT
// and the application never reads or changes templates in any other way
@Repository
public class ScenarioRepository {

    private static final List<String> VISITOR_TABLES =
            List.of("cycle_data", "cycle_history", "symptom_log", "energy_log",
                    "calendar_event");

    private final JdbcClient jdbcClient;

    public ScenarioRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Makes simultaneous resets of one workspace run one after the other
    // Must be called in a transaction, which holds the lock until it ends
    public void lockWorkspace(Long workspaceId) {
        jdbcClient.sql("SELECT id FROM demo_session WHERE id = :workspaceId FOR UPDATE")
                .param("workspaceId", workspaceId)
                .query(Long.class)
                .optional();
    }

    // Deletes all visitor data in one workspace, but not the session itself
    public void clearWorkspace(Long workspaceId) {
        for (String table : VISITOR_TABLES) {
            jdbcClient.sql("DELETE FROM " + table + " WHERE workspace_id = :workspaceId")
                    .param("workspaceId", workspaceId)
                    .update();
        }
    }

    // Copies a scenario into an empty workspace, turning its day offsets into
    // dates relative to today
    public void copyInto(Long workspaceId, Scenario scenario, LocalDate today) {

        // The active cycle's start is also the setup's last period
        copy("""
                INSERT INTO cycle_data (workspace_id, cycle_length, period_length, last_period)
                SELECT :workspaceId, scenario.cycle_length, scenario.period_length,
                       CAST(:today AS date) + (
                           SELECT max(start_offset) FROM scenario_cycle
                           WHERE scenario_key = scenario.scenario_key)
                FROM scenario
                WHERE scenario.scenario_key = :scenario
                """, workspaceId, scenario, today);

        // The last cycle has no next start, so it is the active one
        copy("""
                INSERT INTO cycle_history (
                    workspace_id, cycle_number, status, actual_start_date, actual_end_date,
                    actual_period_length, actual_cycle_length, created_at, updated_at)
                SELECT :workspaceId, cycle_number,
                       CASE WHEN next_start IS NULL THEN 'ACTIVE' ELSE 'COMPLETED' END,
                       CAST(:today AS date) + start_offset,
                       CAST(:today AS date) + start_offset + period_length - 1,
                       period_length, next_start - start_offset,
                       localtimestamp, localtimestamp
                FROM (
                    SELECT *, lead(start_offset) OVER (ORDER BY cycle_number) AS next_start
                    FROM scenario_cycle
                    WHERE scenario_key = :scenario) AS cycle
                ORDER BY cycle_number
                """, workspaceId, scenario, today);

        copy("""
                INSERT INTO symptom_log (workspace_id, log_date, symptom, intensity)
                SELECT :workspaceId, CAST(:today AS date) + day_offset, symptom, intensity
                FROM scenario_symptom
                WHERE scenario_key = :scenario
                ORDER BY day_offset, id
                """, workspaceId, scenario, today);

        copy("""
                INSERT INTO energy_log (workspace_id, log_date, rating)
                SELECT :workspaceId, CAST(:today AS date) + day_offset, rating
                FROM scenario_energy
                WHERE scenario_key = :scenario
                ORDER BY day_offset
                """, workspaceId, scenario, today);

        copy("""
                INSERT INTO calendar_event (workspace_id, event_date, event_text)
                SELECT :workspaceId, CAST(:today AS date) + day_offset, event_text
                FROM scenario_calendar_event
                WHERE scenario_key = :scenario
                ORDER BY day_offset, id
                """, workspaceId, scenario, today);
    }

    private void copy(String sql, Long workspaceId, Scenario scenario, LocalDate today) {
        jdbcClient.sql(sql)
                .param("workspaceId", workspaceId)
                .param("scenario", scenario.name())
                .param("today", today)
                .update();
    }
}
