package com.protectyou.workbench.messaging;

/** The repairer's system didn't take the message. The sender records the message and tries again later. */
public class RepairerUnavailableException extends RuntimeException {

	public RepairerUnavailableException(String message) {
		super(message);
	}
}
