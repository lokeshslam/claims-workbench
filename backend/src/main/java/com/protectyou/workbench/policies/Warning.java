package com.protectyou.workbench.policies;

import com.protectyou.workbench.shared.Money;

/**
 * Something the adjuster should see before deciding. When amount is not null, the UI shows the message
 * followed by the formatted amount, for example "Latest estimate exceeds the reserve by ₹15,000".
 */
public record Warning(String code, Severity severity, String message, Money amount) {
}
