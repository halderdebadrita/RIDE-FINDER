package com.ridefinder.matching;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matches")
@Tag(name = "Matching")
public class MatchController {
    private final MatchingService matching;

    public MatchController(MatchingService matching) {
        this.matching = matching;
    }

    @PostMapping("/search")
    @Operation(summary = "Find rides whose road route overlaps your journey, ranked by match score")
    public MatchDtos.SearchResponse search(@CurrentUser AuthUser user, @Valid @RequestBody MatchDtos.SearchRequest req) {
        return matching.search(user.id(), req);
    }
}
