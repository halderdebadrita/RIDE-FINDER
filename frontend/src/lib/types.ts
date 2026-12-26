export type Role = 'STUDENT' | 'ADMIN'
export type Gender = 'FEMALE' | 'MALE' | 'NON_BINARY' | 'UNDISCLOSED'
export type VerificationLevel = 'UNVERIFIED' | 'EMAIL_VERIFIED' | 'INSTITUTION_VERIFIED'
export type VehicleType = 'CAB' | 'AUTO' | 'PERSONAL_CAR' | 'OTHER'
export type RideStatus = 'OPEN' | 'FULL' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type RequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN'

export interface LatLng {
  lat: number
  lng: number
}

export interface Place {
  name: string
  location: LatLng
}

export interface PlaceOption extends Place {
  description: string
  category: string
  source: 'CURATED' | 'OPENSTREETMAP'
}

export interface Me {
  id: string
  email: string
  fullName: string
  department?: string
  yearOfStudy?: number
  gender: Gender
  role: Role
  status: string
  emailVerified: boolean
  verificationLevel: VerificationLevel
  onboarded: boolean
  avatarUrl?: string
  phone?: string
  bio?: string
  contactPreference: 'IN_APP' | 'PHONE' | 'BOTH'
  rating?: number
  ratingCount: number
  ridesCompleted: number
  ridesCancelled: number
  createdAt: string
}

export interface PublicUser {
  id: string
  fullName: string
  department?: string
  yearOfStudy?: number
  avatarUrl?: string
  verificationLevel: VerificationLevel
  rating?: number
  ratingCount: number
  ridesCompleted: number
  ridesCancelled: number
  reliability: number
  memberSince: string
}

export interface Host {
  id: string
  fullName: string
  avatarUrl?: string
  verificationLevel: VerificationLevel
  rating?: number
  ratingCount: number
  ridesCompleted: number
  reliability: number
  department?: string
}

export interface RideSummary {
  id: string
  host: Host
  origin: Place
  destination: Place
  departureTime: string
  flexibilityMinutes: number
  totalSeats: number
  seatsAvailable: number
  vehicleType: VehicleType
  estimatedFare: number
  womenOnly: boolean
  status: RideStatus
  routeDistanceKm: number
  routeDurationMin: number
  routeSource: 'ROAD_NETWORK' | 'ESTIMATE'
}

export interface Participant {
  userId: string
  fullName: string
  avatarUrl?: string
  verificationLevel: VerificationLevel
  rating?: number
  pickupName: string
  dropoffName: string
  status: string
  phone?: string
}

export interface FareLine {
  userId: string
  name: string
  role: 'HOST' | 'RIDER'
  from: string
  to: string
  distanceKm: number
  amount: number
}

export interface FareBreakdown {
  totalFare: number
  routeDistanceKm: number
  lines: FareLine[]
  method: string
  estimate: boolean
}

export type ViewerRole = 'HOST' | 'PARTICIPANT' | 'REQUESTED' | 'NONE' | 'ADMIN'

export interface RideDetail {
  ride: RideSummary
  notes?: string
  pickupNotes?: string
  luggageAllowed: boolean
  noSmoking: boolean
  route: [number, number][]
  viewerRole: ViewerRole
  myRequest?: { id: string; status: RequestStatus; pickupName: string; dropoffName: string; createdAt: string }
  participants?: Participant[]
  fare?: FareBreakdown
  pendingRequestCount?: number
  canChat: boolean
  canRequest: boolean
  requestBlockedReason?: string
  cancelReason?: string
  startedAt?: string
  completedAt?: string
  canReview: boolean
}

export interface Match {
  ride: RideSummary
  score: number
  compatibility: 'EXCELLENT' | 'GOOD' | 'FAIR' | 'WEAK'
  sharedDistanceKm: number
  coveragePercent: number
  pickupGapKm: number
  dropoffGapKm: number
  meetPoint: LatLng
  leavePoint: LatLng
  detourKm: number
  extraMinutes: number
  detourSource: 'ROAD_NETWORK' | 'ESTIMATE' | 'NOT_COMPUTED'
  departureDiffMinutes: number
  timing: 'ON_TIME' | 'CLOSE' | 'FLEXIBLE'
  estimatedContribution: number
  reasons: string[]
  components: Record<string, number>
  route: [number, number][]
}

export interface SearchResponse {
  matches: Match[]
  yourRouteKm: number
  yourRouteMinutes: number
  routeSource: string
  yourRoute: [number, number][]
  candidatesConsidered: number
  notes: string[]
}

export interface JoinRequest {
  id: string
  rideId: string
  rider: Host
  pickupName: string
  dropoffName: string
  distanceKm: number
  estimatedContribution: number
  message?: string
  status: RequestStatus
  decisionNote?: string
  createdAt: string
  decidedAt?: string
}

export interface MyRides {
  hosting: RideSummary[]
  joined: { ride: RideSummary; participantStatus: string; pickupName: string; dropoffName: string }[]
  requests: { requestId: string; status: RequestStatus; ride: RideSummary; pickupName: string; dropoffName: string; createdAt: string }[]
}

export interface ChatMessage {
  id: string
  rideId: string
  sender?: { id: string; fullName: string; avatarUrl?: string }
  kind: 'TEXT' | 'SYSTEM'
  body: string
  createdAt: string
}

export interface Notification {
  id: string
  type: string
  title: string
  body: string
  link?: string
  rideId?: string
  read: boolean
  createdAt: string
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface SavedRoute {
  id: string
  label: string
  origin: Place
  destination: Place
  daysOfWeek: number
  windowStart: string
  windowEnd: string
  alertsEnabled: boolean
  createdAt: string
}

export interface Review {
  id: string
  rideId: string
  reviewerId: string
  reviewerName: string
  reviewerAvatarUrl?: string
  revieweeId: string
  revieweeName: string
  rating: number
  comment?: string
  hidden: boolean
  createdAt: string
}

export interface ReviewTarget {
  userId: string
  fullName: string
  avatarUrl?: string
  role: 'HOST' | 'RIDER'
  reviewed: boolean
}

export interface Preferences {
  emailNotifications: boolean
  rideAlerts: boolean
  chatEmailNotifications: boolean
  sharePhoneWithParticipants: boolean
  womenOnlyDefault: boolean
}

export interface EmergencyContact {
  id: string
  name: string
  phone: string
  relationship?: string
}

export type ReportCategory =
  | 'HARASSMENT'
  | 'INAPPROPRIATE_BEHAVIOUR'
  | 'MISLEADING_DETAILS'
  | 'UNSAFE_DRIVING'
  | 'SUSPICIOUS_ACTIVITY'
  | 'OTHER'

export interface ReportItem {
  id: string
  reporterId: string
  reporterName: string
  reportedUserId: string
  reportedUserName: string
  rideId?: string
  category: ReportCategory
  description: string
  status: 'OPEN' | 'IN_REVIEW' | 'RESOLVED' | 'DISMISSED'
  resolutionNote?: string
  createdAt: string
  resolvedAt?: string
}

export interface ShareLink {
  id: string
  expiresAt: string
  revokedAt?: string
  viewCount: number
  active: boolean
  includeParticipants: boolean
  includeEmergencyContacts: boolean
  createdAt: string
}

export interface PublicTrip {
  status: RideStatus
  origin: Place
  destination: Place
  departureTime: string
  startedAt?: string
  completedAt?: string
  route: [number, number][]
  vehicleType: VehicleType
  hostFirstName: string
  hostVerification: VerificationLevel
  sharedBy: string
  companions?: string[]
  emergencyContacts?: { name: string; phone: string; relationship?: string }[]
  linkExpiresAt: string
  disclaimer: string
}
