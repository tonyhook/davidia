import { bootstrapAdmin } from '@davidia/admin';
import example from '@davidia/biz-example';

bootstrapAdmin([
  {
    packageName: '@davidia/biz-example',
    plugin: example,
  },
]).catch(console.error);
