package com.protectyou.workbench.messaging;

/** The way out to repairers' systems (ADR 0007). Only FakeRepairerGateway exists; a real partner API would be another. */
public interface RepairerGateway {

	/** Delivers one message, or throws (for example RepairerUnavailableException) if the repairer's system refuses it. */
	void send(RepairerDelivery delivery);
}
