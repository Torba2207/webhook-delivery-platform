/**
 * Event ingestion: accepts events idempotently and fans them out into deliveries.
 */
@ApplicationModule(displayName = "Events")
package io.github.torba2207.webhooks.event;

import org.springframework.modulith.ApplicationModule;
