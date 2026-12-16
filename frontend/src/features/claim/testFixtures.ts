import type { Assessment, ClaimDetail, ClaimDocument, Estimate, Message, StatusChange } from './api'

const inr = (amount: string) => ({ amount, currency: 'INR' })

/** The demo claim MC-2026-0012 as the API returns it. */
export const demoClaim: ClaimDetail = {
  id: 12,
  number: 'MC-2026-0012',
  type: 'MOTOR',
  status: 'UNDER_REVIEW',
  market: 'IN_NORTH',
  currency: 'INR',
  version: 0,
  reportedAt: '2026-12-02T14:00:00Z',
  assignedAdjuster: { id: 1, name: 'Ananya Rao' },
  repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  claimant: { name: 'Rohan Iyer', phone: '+91 98100 45678', email: 'rohan.iyer@example.com' },
  incident: {
    date: '2026-12-02',
    location: 'Outer Ring Road, Munirka, New Delhi',
    lossType: 'OWN_DAMAGE',
    description: 'Rear-ended by a bus at a red light.',
  },
  policy: {
    id: 12,
    number: 'POL-MTR-10012',
    holderName: 'Rohan Iyer',
    vehicleRegistration: 'DL 3C AB 1234',
    coverType: 'COMPREHENSIVE',
    startDate: '2026-04-01',
    endDate: '2027-03-31',
    status: 'ACTIVE',
    limit: inr('500000.00'),
    excess: inr('5000.00'),
  },
  money: {
    reserve: inr('70000.00'),
    paid: inr('0.00'),
    outstanding: inr('70000.00'),
    potential: inr('495000.00'),
    latestEstimate: inr('85000.00'),
    payable: null,
  },
  warnings: [
    { code: 'ESTIMATE_EXCEEDS_RESERVE', severity: 'WARNING', message: 'Latest estimate exceeds the reserve by', amount: inr('15000.00') },
    { code: 'EXCESS_APPLIES', severity: 'INFO', message: 'Excess applies:', amount: inr('5000.00') },
  ],
  nextStages: [
    { to: 'AWAITING_INFO', allowed: true, blockedReason: null },
    { to: 'APPROVED', allowed: false, blockedReason: 'Record an assessment that accepts liability first' },
    { to: 'DECLINED', allowed: true, blockedReason: null },
  ],
}

export const demoEstimates: Estimate[] = [
  {
    id: 9,
    amount: inr('85000.00'),
    description: 'Revised after strip-down',
    receivedAt: '2026-12-09T09:00:00Z',
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  },
  {
    id: 8,
    amount: inr('62000.00'),
    description: 'Initial estimate',
    receivedAt: '2026-12-04T05:30:00Z',
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  },
]

export const demoHistory: StatusChange[] = [
  {
    id: 2,
    from: 'OPEN',
    to: 'UNDER_REVIEW',
    reason: null,
    changedBy: { id: 1, name: 'Ananya Rao' },
    changedAt: '2026-12-03T14:00:00Z',
  },
  { id: 1, from: null, to: 'OPEN', reason: 'Claim registered', changedBy: null, changedAt: '2026-12-02T14:00:00Z' },
]

export const demoAssessments: Assessment[] = [
  {
    id: 3,
    liability: 'PARTIAL',
    liabilityPercent: 50,
    approvedAmount: inr('80000.00'),
    reserveAmount: inr('35000.00'),
    reserveReason: 'Shared fault: 50% liability, net of excess',
    acknowledgedWarnings: [],
    notes: 'Police report records both drivers as partly at fault.',
    createdBy: { id: 2, name: 'Vikram Mehta' },
    createdAt: '2026-11-12T09:30:00Z',
  },
]

export const demoMessages: Message[] = [
  {
    id: 1,
    direction: 'OUTBOUND',
    body: 'Please share photos of the rear panel before starting any repairs.',
    status: 'DELIVERED',
    attempts: 1,
    lastError: null,
    sentBy: { id: 1, name: 'Ananya Rao' },
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
    createdAt: '2026-12-05T04:30:00Z',
    deliveredAt: '2026-12-05T04:30:02Z',
  },
  {
    id: 2,
    direction: 'INBOUND',
    body: 'Photos uploaded. The strip-down shows the rear panel also needs replacing; revised estimate sent.',
    status: 'RECEIVED',
    attempts: 0,
    lastError: null,
    sentBy: null,
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
    createdAt: '2026-12-09T08:55:00Z',
    deliveredAt: null,
  },
]

export const demoDocuments: ClaimDocument[] = [
  {
    id: 7,
    fileName: 'rear-damage.jpg',
    contentType: 'image/jpeg',
    sizeBytes: 2_516_582,
    category: 'PHOTO',
    uploadedBy: { id: 1, name: 'Ananya Rao' },
    uploadedAt: '2026-12-05T05:00:00Z',
  },
]
