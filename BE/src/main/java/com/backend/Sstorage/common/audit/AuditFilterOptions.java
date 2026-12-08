package com.backend.Sstorage.common.audit;

import java.util.List;

public record AuditFilterOptions(List<String> actors, List<String> actions) {}
