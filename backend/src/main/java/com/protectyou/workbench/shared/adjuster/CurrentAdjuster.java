package com.protectyou.workbench.shared.adjuster;

/**
 * The adjuster making the request, from the X-Adjuster-Id header.
 * Declare it as a controller method parameter to require the header on that endpoint.
 */
public record CurrentAdjuster(long id, String name) {
}
