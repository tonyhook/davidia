import { bootstrapAdmin } from '@davidia/admin';

import { dependencies } from '../package.json';

bootstrapAdmin(dependencies, {}).catch(console.error);
