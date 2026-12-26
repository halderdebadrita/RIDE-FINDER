# Route-overlap matching and fare split

## Goal

Find rides whose **route passes near the rider's start and end, in the right order, at a compatible time**, even when the endpoints differ.

The canonical example: a host drives Potheri → Airport at 18:10; a rider goes Estancia → Guindy at 18:25. Estancia sits beside the host's route, and Guindy is a few kilometres off its later part.

## Pipeline (`MatchingService`)

1. **Rider route.** Computed with the routing provider: OSRM, falling back to an estimate.

2. **Candidate query (native SQL, PostGIS).**
   - A cheap index filter, `ST_DWithin(route, point, degrees)`, followed by an exact `ST_DWithin` on `geography` in metres, for both pickup and drop-off.
   - `ST_LineLocatePoint` gives the fraction along the host route for the rider's pickup and drop-off, and `ST_Distance` gives the gap to the route.
   - Also filtered in SQL:
     - status `OPEN`;
     - enough seats;
     - departure within the search window;
     - not the rider's own ride, and not a ride they are already on;
     - blocks in either direction;
     - women-only eligibility.

3. **Scoring (`MatchScorer`, pure Java and unit-tested).**

   Hard rejects:
   - forward span ≤ 2 % of the route, meaning the rider would travel the opposite way;
   - pickup gap > 3 km;
   - drop-off gap > 7 km;
   - departure difference > rider flexibility + host flexibility;
   - coverage < 40 %, meaning the shared distance is too small relative to the rider's trip.

   Weighted components (each 0–1), configurable in `app.matching.weights`:

   | Component | Weight | Meaning |
   |---|---|---|
   | route overlap | 0.25 | shared distance ÷ rider's trip distance |
   | pickup | 0.15 | closeness of the pickup to the route |
   | drop-off | 0.15 | closeness of the drop-off to the route |
   | detour | 0.10 | extra distance for door-to-door service (0 at 12 km or more) |
   | timing | 0.15 | departure difference relative to the combined flexibility |
   | reliability | 0.08 | `(completed + 1) / (completed + cancelled + 2)` |
   | rating | 0.07 | host average rating (neutral when unrated) |
   | preference | 0.05 | vehicle preference |

   The score is scaled to 0–100 and banded as EXCELLENT, GOOD, FAIR or WEAK. Every match carries human-readable reasons, such as "Shares 22.4 km of road with you", "Closest point to your destination is 5.4 km away" and "Leaves 15 min before your preferred time".

4. **Refinement.** For the top 12 candidates, the doorstep detour is computed with a real 4-waypoint route: host origin → rider pickup → rider drop-off → host destination. Candidates are then re-scored.

5. **Defence in depth.** `MatchEligibility` re-checks status, seats, women-only rules, blocks and departure in Java, and `RequestService` re-runs the same checks when a join request is created.

6. **Sorting.** Best match (default), closest departure, cheapest contribution or least detour.

## Fare split (`FareSplitter`)

1. The route is cut at every boarding and alighting fraction.
2. Each segment's cost is `fare × segment length` and is split equally among everyone aboard. The host is aboard the whole way.
3. Amounts are rounded to whole rupees with the **largest-remainder method**, so the shares always add up exactly to the fare. A randomised test checks thousands of cases.
4. Riders pay at least `app.fares.minimum-rider-contribution` (₹20); the difference comes out of the host's share.

Example: ₹1,200 over 30 km, with A riding 0–10 km, B 0–20 km and C 10–30 km. A pays ₹133, B ₹267, C ₹333 and the host the remainder. Longer journeys pay more, and nobody pays for stretches they aren't on.

## Routing providers

- `OsrmRoutingProvider` uses the OSRM HTTP API and returns GeoJSON geometry. The default is the public demo server, which is for light use only. For real traffic, self-host OSRM with an India extract, or add an OpenRouteService provider (see TODO).
- `EstimateRoutingProvider` works offline: haversine distance × 1.35 circuity at 32 km/h, with a densified straight line as geometry. Results are flagged `ESTIMATE`, and the UI says so.
- `RoutingService` adds an LRU cache and geometry downsampling, falls back on failure, and backs off for 60 s after a failure.
