package com.protectyou.workbench.messaging;

/** Outbound messages go Sending → Delivered, or Sending → Failed after 5 attempts. Inbound ones are Received. */
public enum DeliveryStatus {
	SENDING, DELIVERED, FAILED, RECEIVED
}
