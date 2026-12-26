package com.ridefinder.fares;

import com.ridefinder.common.AppProperties;
import com.ridefinder.requests.Participant;
import com.ridefinder.requests.ParticipantStatus;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideDtos;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Builds fare breakdowns and quotes for rides. Amounts are estimates computed only on the server. */
@Service
public class FareService {
    public static final String METHOD = "Distance-based segment split: each stretch of the route costs its share of the "
            + "total fare, divided equally between everyone in the vehicle on that stretch. Rounded to whole rupees; "
            + "contributions always add up to the total.";
    private final AppProperties props;

    public FareService(AppProperties props) {
        this.props = props;
    }

    public RideDtos.FareBreakdownDto breakdown(Ride ride, List<Participant> participants) {
        List<Participant> riding = participants.stream()
                .filter(p -> p.getStatus() != ParticipantStatus.CANCELLED).toList();
        List<FareSplitter.Traveller> travellers = new ArrayList<>();
        travellers.add(new FareSplitter.Traveller(ride.getHost().getId().toString(), 0, 1, true));
        riding.forEach(p -> travellers.add(new FareSplitter.Traveller(p.getUser().getId().toString(),
                p.getPickupFraction(), p.getDropoffFraction(), false)));
        Map<String, FareSplitter.Share> shares = FareSplitter.split(ride.getEstimatedFare(), travellers,
                        props.fares().minimumRiderContribution()).stream()
                .collect(Collectors.toMap(FareSplitter.Share::key, Function.identity()));

        double km = ride.getRouteDistanceM() / 1000.0;
        List<RideDtos.FareLineDto> lines = new ArrayList<>();
        lines.add(new RideDtos.FareLineDto(ride.getHost().getId(), ride.getHost().getFullName(), "HOST",
                ride.getOriginName(), ride.getDestinationName(), round1(km),
                shares.get(ride.getHost().getId().toString()).amount()));
        for (Participant p : riding) {
            lines.add(new RideDtos.FareLineDto(p.getUser().getId(), p.getUser().getFullName(), "RIDER",
                    p.getPickupName(), p.getDropoffName(), round1(km * (p.getDropoffFraction() - p.getPickupFraction())),
                    shares.get(p.getUser().getId().toString()).amount()));
        }
        return new RideDtos.FareBreakdownDto(ride.getEstimatedFare(), round1(km), lines, METHOD, true);
    }

    /** Estimated contribution for a prospective rider joining the current group. */
    public int quote(Ride ride, List<Participant> participants, UUID riderId, double pickupFraction, double dropoffFraction) {
        List<FareSplitter.Traveller> travellers = new ArrayList<>();
        travellers.add(new FareSplitter.Traveller("host", 0, 1, true));
        participants.stream().filter(p -> p.getStatus() == ParticipantStatus.CONFIRMED)
                .forEach(p -> travellers.add(new FareSplitter.Traveller(p.getId().toString(),
                        p.getPickupFraction(), p.getDropoffFraction(), false)));
        travellers.add(new FareSplitter.Traveller("me:" + riderId, clamp(pickupFraction), clamp(Math.max(pickupFraction, dropoffFraction)), false));
        return FareSplitter.split(ride.getEstimatedFare(), travellers, props.fares().minimumRiderContribution()).stream()
                .filter(s -> s.key().equals("me:" + riderId)).findFirst().map(FareSplitter.Share::amount).orElse(0);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
