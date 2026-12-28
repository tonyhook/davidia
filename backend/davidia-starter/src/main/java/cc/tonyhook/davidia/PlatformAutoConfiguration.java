package cc.tonyhook.davidia;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ComponentScan("cc.tonyhook.davidia.core")
@Import({AdminWebConfiguration.class, PluginWebConfiguration.class, ApiExceptionHandler.class})
public class PlatformAutoConfiguration {
}
