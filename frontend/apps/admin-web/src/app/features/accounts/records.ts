export interface Account {
  id: number;
  username: string;
  enabled: boolean;
  memberEnabled: boolean;
  administrator: boolean;
  external: boolean;
}

export interface AccountAction {
  path: string;
  action:
    | 'create'
    | 'reset'
    | 'grant'
    | 'revoke'
    | 'enable'
    | 'disable'
    | 'suspend'
    | 'resume'
    | 'appoint';
  username?: string;
  administratorId?: number;
}

export interface Administrator {
  id: number;
  username: string;
}

export interface AdministratorList {
  vacant: boolean;
  owned: Administrator[];
}

export interface AdministratorDialogData {
  path: string;
  name: string;
  tenant: boolean;
  namespaceId?: number;
}
