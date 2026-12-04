export type EnerlinkPortal = 'AUTOEASTERN' | 'JAC_ECUADOR' | 'KIA_ECUADOR';
export interface EnerlinkPortalIdentity {
  readonly id: string;
  readonly equipmentId: string;
  readonly portal: EnerlinkPortal;
  readonly assetName: string;
  readonly chargerName: string;
  readonly state: 'PROPOSED' | 'VERIFIED' | 'RETIRED';
  readonly version: number;
  readonly legacyIdentityId?: string | null;
  readonly verifiedBy?: string | null;
  readonly verifiedAt?: string | null;
  readonly verificationReason?: string | null;
}
export interface EnerlinkPortalProposal {
  readonly portal: EnerlinkPortal;
  readonly assetName: string;
  readonly chargerName: string;
  readonly legacyIdentityId?: string;
}
