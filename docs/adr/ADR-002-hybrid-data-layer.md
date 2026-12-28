# ADR-002: Use Hybrid Data Item + Message API for Phone-to-Watch Communication

**Status:** Accepted

## Context

The phone and watch need to communicate transit data. Data Items provide reliable state sync but may have latency. Message API provides low-latency delivery but does not guarantee delivery.

## Decision

Use Data Items for full TransitData payload sync on path `/transit/state`. Use Message API for immediate alerts on path `/transit/alert` and navigation ended on `/transit/nav_ended`.

## Consequences

- Reliable state sync via Data Items.
- Low-latency alerts via Message API.
- Increased complexity: two communication paths to manage.
- Must handle reconnection and deduplication on both sides.
