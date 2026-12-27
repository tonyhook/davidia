export interface InvitationRole {
  id: number;
  name: string;
}

export interface InvitationItem {
  invitation: {
    id: number;
    tenantId: number;
    tenant: string;
    issuer: string | null;
    recipient: string | null;
    expiresAt: number;
    administrator: boolean;
    approval: boolean;
  };
  status: 'OPEN' | 'PENDING' | 'JOINED' | 'REJECTED' | 'INVALID' | 'EXPIRED';
  review: boolean;
  roles: InvitationRole[];
}

export interface InvitationInbox {
  administrator: boolean;
  roles: InvitationRole[];
  items: InvitationItem[];
}

export interface InvitationLink {
  token: string;
  expiresAt: number;
}

export function invitationUrl(origin: string, token: string) {
  return new URL('/join#' + token, origin).href;
}
