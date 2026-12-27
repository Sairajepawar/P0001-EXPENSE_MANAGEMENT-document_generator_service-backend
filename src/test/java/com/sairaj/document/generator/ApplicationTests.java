package com.sairaj.document.generator;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"aws.sqs.enabled=false",
		"orchestrator.base-url=http://localhost:9999"
})
class ApplicationTests {

	@Test
	void contextLoads() {
	}

}
