import { bootstrapAdmin } from '@davidia/admin';
import example from '@davidia/biz-example';

import { dependencies } from '../package.json';

bootstrapAdmin(dependencies, { '@davidia/biz-example': example }).catch(console.error);
