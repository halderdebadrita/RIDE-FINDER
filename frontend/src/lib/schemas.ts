import { z } from 'zod'

export const ALLOWED_DOMAINS = ((import.meta.env.VITE_ALLOWED_EMAIL_DOMAINS as string | undefined) ?? 'srmist.edu.in')
  .split(',')
  .map((d) => d.trim().toLowerCase())
  .filter(Boolean)

const password = z
  .string()
  .min(8, 'At least 8 characters')
  .max(72, 'At most 72 characters')
  .regex(/[A-Za-z]/, 'Include a letter')
  .regex(/\d/, 'Include a number')

export const srmEmail = z
  .string()
  .trim()
  .email('Enter a valid email')
  .refine((e) => ALLOWED_DOMAINS.some((d) => e.toLowerCase().endsWith('@' + d)), {
    message: `Use your SRM email (@${ALLOWED_DOMAINS[0]})`,
  })

export const registerSchema = z
  .object({
    fullName: z.string().trim().min(2, 'Enter your full name').max(120),
    email: srmEmail,
    password,
    confirm: z.string(),
    department: z.string().trim().min(2, 'Enter your department').max(120),
    yearOfStudy: z.coerce.number().int().min(1, 'Pick your year').max(6),
  })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'Passwords don’t match' })

export const loginSchema = z.object({
  email: z.string().trim().email('Enter a valid email'),
  password: z.string().min(1, 'Enter your password'),
})

export const resetSchema = z
  .object({ password, confirm: z.string() })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'Passwords don’t match' })

export const placeSchema = z.object({
  name: z.string().min(1),
  location: z.object({ lat: z.number(), lng: z.number() }),
})

export const rideSchema = z
  .object({
    origin: placeSchema.nullable().refine((v) => v !== null, 'Choose a starting point'),
    destination: placeSchema.nullable().refine((v) => v !== null, 'Choose a destination'),
    date: z.string().min(1, 'Pick a date'),
    time: z.string().min(1, 'Pick a time'),
    flexibilityMinutes: z.coerce.number().int().min(0).max(180),
    totalSeats: z.coerce.number().int().min(1, 'At least 1 seat').max(7, 'At most 7 seats'),
    vehicleType: z.enum(['CAB', 'AUTO', 'PERSONAL_CAR', 'OTHER']),
    estimatedFare: z.coerce.number().int().min(0, 'Fare can’t be negative').max(100000),
    notes: z.string().max(500).optional(),
    pickupNotes: z.string().max(300).optional(),
    womenOnly: z.boolean(),
    luggageAllowed: z.boolean(),
    noSmoking: z.boolean(),
  })
  .refine((v) => new Date(`${v.date}T${v.time}:00+05:30`).getTime() > Date.now() + 5 * 60_000, {
    path: ['time'],
    message: 'Departure must be at least 5 minutes from now',
  })

export type FieldErrors = Record<string, string>

export function zodErrors(err: z.ZodError): FieldErrors {
  const out: FieldErrors = {}
  for (const issue of err.issues) {
    const key = issue.path.join('.')
    if (!out[key]) out[key] = issue.message
  }
  return out
}
