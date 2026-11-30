// Shapes of the JSON our Java API sends back. Keep these in sync with the Java DTO records.

export type Role = 'CONSUMER' | 'LIBRARIAN' | 'ADMIN';

export interface Profile {
  id: string;
  role: Role;
  name: string;
  email: string;
  phone?: string | null;
  city?: string | null;
  lat?: number | null;
  lng?: number | null;
  createdAt: number;
  store: 'MongoDB' | 'SQLite';
  emailVerified?: boolean;
}

export interface AuthResponse {
  token: string;
  user: Profile;
}

export interface RegisterRequest {
  role: Role;
  name: string;
  email: string;
  phone?: string;
  password: string;
  city?: string;
  lat?: number | null;
  lng?: number | null;
  adminCode?: string;
}

export type LibraryStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';

export interface Library {
  id: number;
  name: string;
  description?: string | null;
  address: string;
  city: string;
  lat: number;
  lng: number;
  pricePerHour: number;
  openTime?: string | null;
  closeTime?: string | null;
  open24x7: boolean;
  amenities: string[];
  phone?: string | null;
  status: LibraryStatus;
  rejectReason?: string | null;
  distanceKm?: number | null;
  totalSeats: number;
  ownerId: number;
  ownerName?: string | null;
  media: Media[];
  coverUrl?: string | null;
  tourUrl?: string | null;
  upiId?: string | null;
  hasUpiQr: boolean;
  kycStatus: KycStatus;
  // Phase A
  weekDiscount: number;
  monthDiscount: number;
  rules?: string | null;
  rating?: number | null;
  reviewCount: number;
  seatTypes: SeatType[];
  // pricing + admin
  peakPercent: number;
  peakSlot: Slot;
  weekendPercent: number;
  commissionPercent: number;
  boost: number;
  zones: string[];
}

export type MediaKind = 'PHOTO' | 'TOUR_360';
export interface Media {
  id: number;
  kind: MediaKind;
  url: string;
}

export type KycStatus = 'NOT_SUBMITTED' | 'SUBMITTED' | 'VERIFIED' | 'REJECTED';
export interface Kyc {
  ownerId: number;
  status: KycStatus;
  fullNameOnId?: string | null;
  aadhaarMasked?: string | null;
  panNumber?: string | null;
  upiId?: string | null;
  hasAadhaarFile: boolean;
  hasPanFile: boolean;
  hasUpiQr: boolean;
  idFilesDeleted?: boolean;
  consentVersion?: string | null;
  rejectReason?: string | null;
  submittedAt?: number | null;
  verifiedAt?: number | null;
}

/** Owner's live seat layout */
export type SeatLiveStatus = 'FREE' | 'BOOKED' | 'CHECKED_IN' | 'OFF';
export interface SeatStatus {
  id: number;
  label: string;
  type: SeatType;
  priceMultiplier: number;
  active: boolean;
  status: SeatLiveStatus;
  consumerName?: string | null;
  code?: string | null;
  slotLabel?: string | null;
  zone: string;
}

export interface LibraryRequest {
  name: string;
  description: string;
  address: string;
  city: string;
  lat: number;
  lng: number;
  pricePerHour: number;
  openTime: string;
  closeTime: string;
  open24x7: boolean;
  amenities: string[];
  phone: string;
  tourUrl: string;
  weekDiscount: number;
  monthDiscount: number;
  rules: string;
  peakPercent: number;
  peakSlot: string;
  weekendPercent: number;
}

export type SeatType = 'STANDARD' | 'POWER' | 'CUBICLE' | 'WOMEN';

export interface Seat {
  id: number;
  label: string;
  type: SeatType;
  priceMultiplier: number;
  active: boolean;
  booked: boolean;
  zone: string;
}

export type Slot = 'MORNING' | 'AFTERNOON' | 'EVENING' | 'FULL_DAY';
export type BookingStatus = 'CONFIRMED' | 'CHECKED_IN' | 'COMPLETED' | 'CANCELLED';

export interface Booking {
  id: number;
  code: string;
  libraryId: number;
  libraryName: string;
  libraryAddress: string;
  lat: number;
  lng: number;
  seatId: number;
  seatLabel: string;
  date: string;
  slot: Slot;
  slotLabel: string;
  startHour: number;
  endHour: number;
  amount: number;
  status: BookingStatus;
  paymentMode: string;
  createdAt: number;
  checkedInAt?: number | null;
  refundAmount?: number | null;
  consumerName?: string | null;
  paid: boolean;
  libraryUpiId?: string | null;
  // Phase A: passes, discounts, reviews
  days: number;
  endDate: string;
  baseAmount: number;
  discount: number;
  couponCode?: string | null;
  reviewed: boolean;
  libraryPhone?: string | null;
}

/** 1 day, 7-day pass or 30-day pass */
export type PlanDays = 1 | 7 | 30;

export interface Quote {
  perDay: number;
  days: number;
  gross: number;
  planPercent: number;
  planDiscount: number;
  couponCode?: string | null;
  couponDiscount: number;
  couponError?: string | null;
  total: number;
  endDate: string;
}

export interface Review {
  id: string;
  libraryId: number;
  libraryName?: string | null;
  consumerName: string;
  rating: number;
  text: string;
  reply?: string | null;
  repliedAt?: number | null;
  createdAt: number;
}

export interface Coupon {
  id: number;
  code: string;
  title: string;
  percent: number;
  maxDiscount: number;
  minAmount: number;
  active: boolean;
  validUntil?: string | null;
  usedCount: number;
  expired: boolean;
}

export interface CouponRequest {
  code: string;
  title: string;
  percent: number;
  maxDiscount: number;
  minAmount: number;
  validUntil: string;
  active: boolean;
}

export interface AppNotification {
  id: string;
  title: string;
  body: string;
  link?: string | null;
  read: boolean;
  createdAt: number;
}

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED';
export type TicketCategory = 'BOOKING' | 'PAYMENT' | 'REFUND' | 'LIBRARY' | 'APP' | 'OTHER';
export interface TicketMessage {
  from: 'CONSUMER' | 'ADMIN';
  name: string;
  text: string;
  at: number;
}
export interface Ticket {
  id: string;
  consumerId: string;
  consumerName: string;
  consumerEmail?: string | null;
  libraryId?: number | null;
  libraryName?: string | null;
  bookingCode?: string | null;
  category: TicketCategory;
  subject: string;
  status: TicketStatus;
  messages: TicketMessage[];
  createdAt: number;
  updatedAt: number;
}

export type PaymentMode = 'PAY_AT_LIBRARY' | 'UPI_QR' | 'WALLET' | 'ONLINE';

export interface CancelResult {
  booking: Booking;
  refundPercent: number;
  refundAmount: number;
}

export interface OwnerStats {
  libraries: number;
  approvedLibraries: number;
  totalSeats: number;
  bookingsToday: number;
  checkedInNow: number;
  revenueToday: number;
  occupancyPercent: number;
  rating?: number | null;
  reviewCount: number;
}

export interface AdminStats {
  consumers: number;
  librarians: number;
  admins: number;
  librariesApproved: number;
  librariesPending: number;
  librariesRejected: number;
  bookings: number;
  revenue: number;
  openTickets: number;
}

export interface UserRow {
  id: string;
  role: Role;
  name: string;
  email: string;
  city?: string | null;
  active: boolean;
  createdAt: number;
  store: 'MongoDB' | 'SQLite';
}

export interface LatLng {
  lat: number;
  lng: number;
}

// ---------- live seats, closed days ----------
export interface ZoneLive { zone: string; total: number; free: number; }
export interface Closure { id: number; date: string; reason: string; }

// ---------- student: wallet + study ----------
export interface WalletTx {
  id: string;
  type: 'TOPUP' | 'PAYMENT' | 'REFUND' | 'CASHBACK';
  amount: number;
  balanceAfter: number;
  note: string;
  bookingCode?: string | null;
  createdAt: number;
}
export interface Wallet { balance: number; transactions: WalletTx[]; }

export interface StudySession { id: string; minutes: number; label: string; date: string; createdAt: number; }
export interface Achievement { key: string; title: string; detail: string; icon: string; unlocked: boolean; }
export interface Study {
  goalMinutes: number;
  todayMinutes: number;
  streakDays: number;
  totalMinutes: number;
  totalSessions: number;
  week: { date: string; minutes: number }[];
  recent: StudySession[];
  achievements: Achievement[];
}

// ---------- owner money + insights ----------
export interface Bank { holderName?: string | null; bankName?: string | null; ifsc?: string | null; accountMasked?: string | null; saved: boolean; }
export interface SettlementWeek {
  weekStart: string; weekEnd: string; bookings: number; collectedByYou: number; collectedByReadNest: number;
  commission: number; payout: number; status: 'THIS_WEEK' | 'SETTLED';
}
export interface Earnings {
  commissionPercent: number; grossPaid: number; collectedByYou: number; collectedByReadNest: number;
  commission: number; netEarnings: number; unpaidAmount: number; refundsDue: number;
  nextPayout: number; nextPayoutDate: string; weeks: SettlementWeek[]; bank: Bank;
}
export interface LabelCount { label: string; value: number; }
export interface Insights {
  daily: { date: string; bookings: number; revenue: number }[];
  bySlot: LabelCount[];
  byPlan: LabelCount[];
  zones: { zone: string; seats: number; bookedToday: number; percent: number }[];
  checkInRate: number; cancelRate: number; uniqueStudents: number; repeatStudents: number;
  rating?: number | null; reviewCount: number; tips: string[];
}

// ---------- admin ----------
export interface PlatformSettings { commissionPercent: number; walletCashbackPercent: number; }
export interface TxRow {
  bookingId: number; code: string; libraryName: string; studentName: string; date: string; days: number;
  amount: number; commission: number; paymentMode: string; paid: boolean; status: BookingStatus;
  refundAmount?: number | null; refundedAt?: number | null; createdAt: number;
}
export interface RiskAlert {
  key: string; severity: 'HIGH' | 'MEDIUM'; type: 'Student' | 'Library'; title: string; detail: string;
  link: string; actioned: boolean; actionNote?: string | null;
}
export interface RankRow {
  libraryId: number; name: string; city: string; rating?: number | null; reviews: number; bookings30: number;
  checkInRate: number; boost: number; commissionPercent: number; score: number;
}
export interface Analytics {
  daily: { date: string; bookings: number; gross: number; commission: number }[];
  gross30: number; commission30: number; bookings30: number; newStudents30: number;
  byCity: LabelCount[]; bySlot: LabelCount[]; byPayment: LabelCount[]; byPlan: LabelCount[];
}

// ---------- payments (Razorpay) ----------
export interface PaymentConfig { enabled: boolean; testMode: boolean; keyId?: string | null; holdMinutes: number; }
export interface Checkout {
  keyId: string; orderId: string; amountPaise: number; currency: string; name: string; description: string;
  prefillName: string; prefillEmail: string; testMode: boolean;
}
export interface PaymentResult { purpose: 'BOOKING' | 'WALLET'; bookingId?: number | null; amount: number; walletBalance: number; }

// ---------- email codes ----------
export interface OtpSent { message: string; expiresInMinutes: number; resendAfterSeconds: number; devConsole: boolean; }

// ---------- desk QR check-in ----------
export interface CheckinCode { code: string; qrPayload: string; libraryName: string; }
