/**
 * Shapes returned and accepted by the profile API. Personal, emergency and completeness are null unless the viewer may see private details
 * (canSeePrivate); in update payloads a left-out field is kept and "" clears it.
 */
export interface About { headline: string | null; bio: string | null; skills: string[]; pronouns: string | null; linkedinUrl: string | null; githubUrl: string | null; websiteUrl: string | null }
export interface Contact { phone: string | null; city: string | null; country: string | null; timezone: string | null; workMode: string | null }
export interface Manager { userId: number; name: string; profileImageUrl: string | null; jobTitle: string | null }
export interface Work { jobTitle: string | null; employmentType: string | null; dateOfJoining: string | null; reportsTo: Manager | null }
export interface Personal { personalEmail: string | null; personalPhone: string | null; dateOfBirth: string | null; showBirthday: boolean; gender: string | null; bloodGroup: string | null; address: string | null }
export interface Emergency { name: string | null; relation: string | null; phone: string | null }
export interface Missing { key: string; label: string; section: "about" | "contact" | "personal" | "emergency" }
export interface Completeness { percent: number; missing: Missing[] }

export interface ProfileData {
  userId: number; empId: number | null; name: string; email: string; role: string; department: string | null;
  companyName: string; profileImageUrl: string | null; memberSince: string;
  self: boolean; canEditWork: boolean; canSeePrivate: boolean; birthday: string | null;
  about: About; contact: Contact; work: Work; personal: Personal | null; emergency: Emergency | null; completeness: Completeness | null;
}

/** What a person may change about themselves. Leave a field out to keep it; send "" to clear it. */
export interface ProfileUpdate {
  name?: string; headline?: string; bio?: string; skills?: string[]; pronouns?: string;
  phone?: string; city?: string; country?: string; timezone?: string; workMode?: string;
  linkedinUrl?: string; githubUrl?: string; websiteUrl?: string;
  showBirthday?: boolean; personalEmail?: string; personalPhone?: string; dateOfBirth?: string;
  gender?: string; bloodGroup?: string; address?: string;
  emergencyName?: string; emergencyRelation?: string; emergencyPhone?: string;
}
export interface WorkUpdate { jobTitle: string; employmentType: string; dateOfJoining: string; reportsToUserId: number | null }

export interface PersonCard { userId: number; name: string; role: string; department: string | null; jobTitle: string | null; headline: string | null; city: string | null; workMode: string | null; profileImageUrl: string | null }
export interface Directory { items: PersonCard[]; total: number; page: number; size: number; departments: string[] }
export interface Celebration { userId: number; name: string; profileImageUrl: string | null; type: "BIRTHDAY" | "ANNIVERSARY"; date: string; years: number | null }
