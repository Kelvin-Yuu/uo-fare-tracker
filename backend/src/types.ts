export interface DealItem {
  contentHash: string;
  platform: string;
  category: string;
  isPartner: boolean;
  title: string;
  summary: string;
  url: string;
  imageUrl: string | null;
  minPriceLabel: string | null;
  minPriceHkd: number | null;
  fareTierHint: string | null;
  promoCode: string | null;
  destinationIatas: string[];
  saleStartEpochMs: number | null;
  saleEndEpochMs: number | null;
  travelWindowText: string | null;
  publishedAtEpochMs: number;
}

export interface DealWireItem {
  contentHash: string;
  platform: string;
  category: string;
  title: string;
  summary: string;
  url: string;
  imageUrl: string | null;
  minPriceLabel: string | null;
  minPriceHkd: number | null;
  fareTierHint: string | null;
  promoCode: string | null;
  destinationIatas: string[];
  saleStartEpochMs: number | null;
  saleEndEpochMs: number | null;
  travelWindowText: string | null;
  publishedAtEpochMs: number;
}

export interface DealsResponse {
  ok: true;
  updatedAtEpochMs: number;
  count: number;
  items: DealWireItem[];
}

export interface SyncResult {
  ok: true;
  sourcesChecked: number;
  sourcesSucceeded: number;
  newDeals: number;
  updatedDeals: number;
  errors: string[];
}

export interface FareQuery {
  origin: string;
  destination: string;
  tripType: string;
  departDate: string;
  returnDate: string | null;
  flightNumber: string | null;
  currency: string;
}

export interface FareSuccessResponse {
  ok: true;
  priceMinor: number;
  price: number;
  currency: string;
  flightNumber: string | null;
  departDate: string;
  returnDate: string | null;
  bookingUrl: string | null;
  provider: string;
  cached: boolean;
}

export interface IngestResponse {
  ok: true;
  inserted: boolean;
  contentHash: string;
}
