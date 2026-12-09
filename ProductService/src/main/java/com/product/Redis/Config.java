package com.product.Redis;

import com.product.cache.ProductWindowForDashBoard;
import com.product.dto.response.ProductInfoForRedis;
import lombok.AllArgsConstructor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.*;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Configuration
@AllArgsConstructor
public class Config {

    @Bean
    public RedisTemplate<String, String> redisTemplate(
            RedisConnectionFactory connectionFactory) {

        RedisTemplate<String, String> template = new RedisTemplate<>();

        template.setConnectionFactory(connectionFactory);


        template.setKeySerializer(new StringRedisSerializer());


//        RedisSerializer<ProductInfoForRedis> valueSerializer =
//                new JacksonJsonRedisSerializer<>(ProductInfoForRedis.class);

        template.setValueSerializer(new StringRedisSerializer());


        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(new StringRedisSerializer());

        template.afterPropertiesSet();

        return template;
    }


    @Bean
    public RedisCacheManager getCacheManager(RedisConnectionFactory connectionFactory) {
        RedisSerializer<ProductWindowForDashBoard> DashBoardProductsRedisSerializer = new JacksonJsonRedisSerializer<>(ProductWindowForDashBoard.class);
//        RedisSerializer<ProductWindow> productResponseRedisSerializer = new JacksonJsonRedisSerializer<>(ProductWindow.class);

        Map<String, RedisCacheConfiguration> configurationMap = new HashMap<>();
        RedisCacheConfiguration productsForDashBoard = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair
                                .fromSerializer(DashBoardProductsRedisSerializer)
                );

        configurationMap.put("Product:Metadata", productsForDashBoard);

        return RedisCacheManager.builder(connectionFactory)
                .withInitialCacheConfigurations(configurationMap)
                .build();
    }

}
