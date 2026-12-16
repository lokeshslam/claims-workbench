package com.protectyou.workbench.messaging;

/** What is sent to a repairer's system. messageId lets that system recognise a message it has already received. */
public record RepairerDelivery(long messageId, long repairerId, String claimNumber, String body) {
}
