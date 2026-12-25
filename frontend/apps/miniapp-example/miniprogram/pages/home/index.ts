import { origin } from '../../config';
import { createClient, RequestError } from '../../sdk';

interface Home {
  title: string;
  signedIn: boolean;
}

type Action = 'refresh' | 'login' | 'logout';

let client: ReturnType<typeof createClient> | undefined;

function message(error: unknown) {
  if (error instanceof RequestError) {
    switch (error.status) {
      case 401:
        return '登录已失效，请刷新后重新登录。';
      case 404:
        return '请检查小程序登记、插件启用状态和服务地址。';
      case 400:
        return '请检查项目 AppID 和微信登录配置。';
      default:
        return `服务暂时不可用（HTTP ${error.status}）。`;
    }
  }

  return '请求失败，请检查网络和微信服务域名后重试。';
}

Page({
  data: {
    title: 'Example',
    status: '尚未连接',
    signedIn: false,
    ready: false,
    busy: false,
    error: '',
  },

  onLoad() {
    return this.run('refresh');
  },

  refresh() {
    return this.run('refresh');
  },

  toggleSession() {
    if (this.data.ready) {
      return this.run(this.data.signedIn ? 'logout' : 'login');
    }
  },

  async run(action: Action) {
    if (this.data.busy) {
      return;
    }

    try {
      client ??= createClient(wx, origin, 'example');
    } catch {
      this.setData({ error: '请在 config.ts 填写 HTTPS 服务地址（不含路径），然后重新编译。' });
      return;
    }

    this.setData({
      busy: true,
      error: '',
    });

    try {
      if (action !== 'refresh') {
        await client[action]();
      }

      const home = await client.request<Home>('/home');
      this.setData({
        title: home.title,
        status: home.signedIn ? '已登录' : '访客',
        signedIn: home.signedIn,
        ready: true,
      });
    } catch (error) {
      this.setData({
        status: '状态待确认',
        ready: false,
        signedIn: false,
        error: message(error),
      });
    } finally {
      this.setData({ busy: false });
    }
  },
});
