package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.dto.DropRulesResponse;
import com.tombtale.serviceinventory.service.DropService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The drop rates, for {@code game_server} only, which rolls every drop.
 */
@RestController
@RequestMapping("/api/v1/inventory/drop-rules")
@RequiredArgsConstructor
@PreAuthorize(RoleConstants.IS_GAME_SERVER)
public class DropRulesController {

    private final DropService dropService;

    /**
     * @return the rates, and the items that can drop
     */
    @GetMapping
    public DropRulesResponse findDropRules() {
        return dropService.findRules();
    }
}
