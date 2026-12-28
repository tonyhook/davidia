import { deployment } from '../../config';
import { createClient, RequestError } from '../../sdk';

type Tenant = { id: number; name: string };
type Visit = { tenantId: number; signedInAt: number };

const client = () => createClient(wx, 'example', deployment);
let authorization: string | undefined;

Page({
  data: {
    connected: false,
    signedIn: false,
    busy: false,
    tenants: [] as (Tenant & { label: string })[],
    selected: '',
    time: '',
    error: '',
  },

  onLoad() {
    void this.run(async () => {
      await client().get('/home');
      this.setData({ connected: true });
      if (authorization) {
        await this.loadTenants();
      }
    });
  },

  login() {
    void this.run(async () => {
      const code = await loginCode();
      const session = await client().post<{ token: string }>('/login', {
        code,
      });

      authorization = 'Bearer ' + session.token;
      await this.loadTenants();
    });
  },

  select(event: { detail: { value: string } }) {
    if (this.data.busy) {
      return;
    }

    const tenant = this.data.tenants[Number(event.detail.value)];
    this.setData({
      selected: tenant.label,
      time: '',
    });
    void this.run(async () => {
      const [visit] = await client().get<Visit[]>(
        '/tenants/' + tenant.id + '/records',
        authorization,
      );
      this.setData({ time: new Date(visit.signedInAt).toLocaleString() });
    });
  },

  logout() {
    void this.run(async () => {
      await client().post('/logout', {}, authorization);
      this.clear();
    });
  },

  async loadTenants() {
    this.setData({ signedIn: true });
    const tenants = await client().get<Tenant[]>('/tenants', authorization);
    const counts = new Map<string, number>();
    for (const { name } of tenants) {
      counts.set(name, (counts.get(name) ?? 0) + 1);
    }

    this.setData({
      selected: '',
      time: '',
      tenants: tenants.map((tenant) => ({
        ...tenant,
        label: counts.get(tenant.name) === 1 ? tenant.name : `#${tenant.id} · ${tenant.name}`,
      })),
    });
  },

  clear() {
    authorization = undefined;
    this.setData({
      signedIn: false,
      tenants: [],
      selected: '',
      time: '',
    });
  },

  async run(operation: () => Promise<void>) {
    if (this.data.busy) {
      return;
    }

    this.setData({
      busy: true,
      error: '',
    });

    try {
      await operation();
    } catch (error) {
      if (error instanceof RequestError && error.status === 401) {
        this.clear();
        this.setData({ error: '登录已失效，请重新登录。' });
      } else if (error instanceof RequestError && error.status === 403) {
        this.setData({
          error: '访问被拒绝，请检查入口、部署和服务范围。',
          selected: '',
          time: '',
        });
      } else {
        this.setData({
          error: deployment.deploymentKey
            ? '请求失败，请检查网络或稍后重试。'
            : '请先填写部署配置。',
        });
      }
    } finally {
      this.setData({ busy: false });
    }
  },
});

function loginCode() {
  return new Promise<string>((resolve, reject) => {
    wx.login({
      success: ({ code }) => resolve(code),
      fail: () => reject(new Error('WeChat login failed')),
    });
  });
}
