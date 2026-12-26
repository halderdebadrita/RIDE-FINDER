package com.ridefinder.dev;

import com.ridefinder.common.AppProperties;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;
import com.ridefinder.common.Place;
import com.ridefinder.requests.Participant;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.requests.ParticipantStatus;
import com.ridefinder.requests.RequestStatus;
import com.ridefinder.requests.RideRequest;
import com.ridefinder.requests.RideRequestRepository;
import com.ridefinder.reviews.Review;
import com.ridefinder.reviews.ReviewRepository;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideDtos;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.rides.VehicleType;
import com.ridefinder.routing.RouteResult;
import com.ridefinder.routing.RoutingService;
import com.ridefinder.savedroutes.SavedRouteService;
import com.ridefinder.users.Gender;
import com.ridefinder.users.Role;
import com.ridefinder.users.User;
import com.ridefinder.users.UserPreferences;
import com.ridefinder.users.UserPreferencesRepository;
import com.ridefinder.users.UserRepository;
import com.ridefinder.users.VerificationLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Seeds fictional development data (never real students) when the database has no users. Disabled in prod and with
 * DEV_SEED=false. All accounts share the password from {@code app.dev.seed-password}.
 */
@Component
@Profile("!prod & !test")
public class DevDataSeeder {
    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final UserRepository users;
    private final UserPreferencesRepository prefs;
    private final RideRepository rides;
    private final RideRequestRepository requests;
    private final ParticipantRepository participants;
    private final ReviewRepository reviews;
    private final RideService rideService;
    private final SavedRouteService savedRoutes;
    private final RoutingService routing;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final AppProperties props;
    private final Clock clock;

    public DevDataSeeder(UserRepository users, UserPreferencesRepository prefs, RideRepository rides,
                         RideRequestRepository requests, ParticipantRepository participants, ReviewRepository reviews,
                         RideService rideService, SavedRouteService savedRoutes, RoutingService routing,
                         PasswordEncoder encoder, TransactionTemplate tx, AppProperties props, Clock clock) {
        this.users = users;
        this.prefs = prefs;
        this.rides = rides;
        this.requests = requests;
        this.participants = participants;
        this.reviews = reviews;
        this.rideService = rideService;
        this.savedRoutes = savedRoutes;
        this.routing = routing;
        this.encoder = encoder;
        this.tx = tx;
        this.props = props;
        this.clock = clock;
    }

    static final Place SRM = new Place("SRM IST Main Gate, Kattankulathur", new LatLng(12.8231, 80.0444));
    static final Place POTHERI = new Place("Potheri Railway Station", new LatLng(12.8216, 80.0377));
    static final Place ESTANCIA = new Place("Estancia, Potheri", new LatLng(12.8352, 80.0505));
    static final Place AIRPORT = new Place("Chennai International Airport (MAA)", new LatLng(12.9941, 80.1709));
    static final Place GUINDY = new Place("Guindy", new LatLng(13.0067, 80.2206));
    static final Place CENTRAL = new Place("Chennai Central (MGR Central)", new LatLng(13.0827, 80.2752));
    static final Place TAMBARAM = new Place("Tambaram Railway Station", new LatLng(12.9249, 80.1000));
    static final Place VELACHERY = new Place("Velachery", new LatLng(12.9815, 80.2180));
    static final Place KCBT = new Place("Kilambakkam Bus Terminus (KCBT)", new LatLng(12.8730, 80.0830));

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!props.dev().seed() || users.count() > 0) return;
        log.info("Seeding fictional development data...");
        String pw = encoder.encode(props.dev().seedPassword());

        User admin = user("admin@srmist.edu.in", "Platform Admin", "Student Affairs", (short) 4, Gender.UNDISCLOSED, Role.ADMIN, pw);
        User aarav = user("aarav.menon@srmist.edu.in", "Aarav Menon", "Computer Science & Engineering", (short) 3, Gender.MALE, Role.STUDENT, pw);
        User diya = user("diya.krishnan@srmist.edu.in", "Diya Krishnan", "Electronics & Communication", (short) 2, Gender.FEMALE, Role.STUDENT, pw);
        User rohan = user("rohan.iyer@srmist.edu.in", "Rohan Iyer", "Mechanical Engineering", (short) 4, Gender.MALE, Role.STUDENT, pw);
        User meera = user("meera.shankar@srmist.edu.in", "Meera Shankar", "Biotechnology", (short) 1, Gender.FEMALE, Role.STUDENT, pw);
        User karthik = user("karthik.raj@srmist.edu.in", "Karthik Raj", "Information Technology", (short) 2, Gender.MALE, Role.STUDENT, pw);
        User ananya = user("ananya.das@srmist.edu.in", "Ananya Das", "Architecture", (short) 3, Gender.FEMALE, Role.STUDENT, pw);
        User vikram = user("vikram.nair@srmist.edu.in", "Vikram Nair", "Civil Engineering", (short) 3, Gender.MALE, Role.STUDENT, pw);
        rohan.setVerificationLevel(VerificationLevel.INSTITUTION_VERIFIED);
        users.save(rohan);

        LocalDate tomorrow = LocalDate.now(RideService.IST).plusDays(1);
        Instant tomorrow1810 = ZonedDateTime.of(tomorrow, LocalTime.of(18, 10), RideService.IST).toInstant();

        // Scenario A: host posts Potheri -> Chennai Airport, tomorrow 6:10 PM.
        rideService.create(aarav.getId(), new RideDtos.CreateRideRequest(POTHERI, AIRPORT, tomorrow1810, 20, 3,
                VehicleType.CAB, 1100, "Flight at 9:30 PM. Two cabin bags in the boot.", "Pick up near the station entrance.",
                false, true, true));
        rideService.create(diya.getId(), new RideDtos.CreateRideRequest(SRM, CENTRAL,
                ZonedDateTime.of(tomorrow.plusDays(1), LocalTime.of(16, 30), RideService.IST).toInstant(), 30, 3,
                VehicleType.CAB, 1400, "Catching the Chennai Mail. Women-only for comfort.", "Main gate, near the bus bay.",
                true, true, true));
        rideService.create(rohan.getId(), new RideDtos.CreateRideRequest(ESTANCIA, TAMBARAM,
                ZonedDateTime.of(tomorrow, LocalTime.of(9, 0), RideService.IST).toInstant(), 15, 2,
                VehicleType.AUTO, 350, "Morning auto to Tambaram station.", null, false, true, true));
        rideService.create(vikram.getId(), new RideDtos.CreateRideRequest(SRM, VELACHERY,
                ZonedDateTime.of(tomorrow, LocalTime.of(17, 45), RideService.IST).toInstant(), 30, 3,
                VehicleType.PERSONAL_CAR, 600, "Driving home for the weekend. Can drop along GST Road / Medavakkam.", null,
                false, true, true));
        rideService.create(karthik.getId(), new RideDtos.CreateRideRequest(SRM, KCBT,
                ZonedDateTime.of(tomorrow.plusDays(2), LocalTime.of(19, 0), RideService.IST).toInstant(), 20, 3,
                VehicleType.AUTO, 250, "Heading to the Kilambakkam bus terminus for an overnight bus.", null, false, true, true));

        seedCompletedRide(rohan, meera, ananya);

        savedRoutes.create(meera.getId(), new SavedRouteService.SavedRouteRequest("Home on Fridays", SRM, CENTRAL,
                0b0010000, LocalTime.of(15, 0), LocalTime.of(21, 0), true));
        savedRoutes.create(karthik.getId(), new SavedRouteService.SavedRouteRequest("Airport runs", ESTANCIA, AIRPORT,
                127, LocalTime.of(5, 0), LocalTime.of(23, 0), true));
        log.info("Seeded {} users (admin: {}). Password for all: see app.dev.seed-password.", users.count(), admin.getEmail());
    }

    private User user(String email, String name, String dept, short year, Gender gender, Role role, String hash) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setDepartment(dept);
        u.setYearOfStudy(year);
        u.setGender(gender);
        u.setRole(role);
        u.setPasswordHash(hash);
        u.setEmailVerified(true);
        u.setEmailVerifiedAt(clock.instant());
        u.setVerificationLevel(VerificationLevel.EMAIL_VERIFIED);
        u.setOnboarded(true);
        users.save(u);
        prefs.save(new UserPreferences(u.getId()));
        return u;
    }

    /** A ride from last week (completed, with reviews) so profiles and ratings have history. */
    private void seedCompletedRide(User host, User r1, User r2) {
        tx.executeWithoutResult(status -> {
            RouteResult route = routing.route(SRM.location(), AIRPORT.location());
            Instant dep = clock.instant().minus(6, ChronoUnit.DAYS);
            Ride ride = new Ride();
            ride.setHost(users.getReferenceById(host.getId()));
            ride.setOriginName(SRM.name());
            ride.setOriginPoint(GeoUtils.point(SRM.location()));
            ride.setDestinationName(AIRPORT.name());
            ride.setDestinationPoint(GeoUtils.point(AIRPORT.location()));
            ride.setRoute(GeoUtils.lineString(route.geometry()));
            ride.setRouteDistanceM((int) route.distanceM());
            ride.setRouteDurationS((int) route.durationS());
            ride.setRouteSource(route.source().name());
            ride.setDepartureTime(dep);
            ride.setFlexibilityMinutes(15);
            ride.setTotalSeats(3);
            ride.setSeatsAvailable(1);
            ride.setVehicleType(VehicleType.CAB);
            ride.setEstimatedFare(1000);
            ride.setStatus(RideStatus.COMPLETED);
            ride.setStartedAt(dep);
            ride.setCompletedAt(dep.plus(70, ChronoUnit.MINUTES));
            rides.save(ride);
            for (User r : new User[]{r1, r2}) {
                User managed = users.findById(r.getId()).orElseThrow();
                RideRequest q = new RideRequest();
                q.setRide(ride);
                q.setRider(managed);
                q.setPickupName(SRM.name());
                q.setPickupPoint(GeoUtils.point(SRM.location()));
                q.setDropoffName(AIRPORT.name());
                q.setDropoffPoint(GeoUtils.point(AIRPORT.location()));
                q.setPickupFraction(0);
                q.setDropoffFraction(1);
                q.setStatus(RequestStatus.ACCEPTED);
                q.setDecidedAt(dep.minus(1, ChronoUnit.DAYS));
                requests.save(q);
                Participant p = new Participant();
                p.setRide(ride);
                p.setUser(managed);
                p.setRequestId(q.getId());
                p.setPickupName(SRM.name());
                p.setDropoffName(AIRPORT.name());
                p.setPickupFraction(0);
                p.setDropoffFraction(1);
                p.setStatus(ParticipantStatus.COMPLETED);
                p.setJoinedAt(dep.minus(1, ChronoUnit.DAYS));
                participants.save(p);
                managed.setRidesCompleted(managed.getRidesCompleted() + 1);
                review(ride, managed, users.findById(host.getId()).orElseThrow(), 5, "Punctual and friendly, smooth ride to the airport.");
            }
            User h = users.findById(host.getId()).orElseThrow();
            h.setRidesCompleted(h.getRidesCompleted() + 1);
            review(ride, h, users.findById(r1.getId()).orElseThrow(), 5, "Was ready on time. Great company!");
        });
    }

    private void review(Ride ride, User from, User to, int rating, String comment) {
        Review r = new Review();
        r.setRideId(ride.getId());
        r.setReviewer(from);
        r.setReviewee(to);
        r.setRating((short) rating);
        r.setComment(comment);
        reviews.save(r);
        to.setRatingSum(to.getRatingSum() + rating);
        to.setRatingCount(to.getRatingCount() + 1);
    }
}
