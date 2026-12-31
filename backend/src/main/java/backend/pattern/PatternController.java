package backend.pattern;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/patterns")
public class PatternController {

    private final PatternService patternService;

    public PatternController(PatternService patternService) {
        this.patternService = patternService;
    }

    // GET /api/patterns
    // Returns the energy and symptom patterns found in the logged history
    @GetMapping
    public CyclePatterns getPatterns() {
        return patternService.findPatterns();
    }
}
