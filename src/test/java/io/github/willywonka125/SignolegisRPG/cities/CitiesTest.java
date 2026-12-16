package io.github.willywonka125.SignolegisRPG.cities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.cities.ContractBoard.Contract;

class CitiesTest {

	@Test
	void aBoardIsTheSameEveryTimeItIsAskedFor() {
		assertEquals(ContractBoard.offered("swg:42", 20000), ContractBoard.offered("swg:42", 20000));
	}

	@Test
	void threeDaysOfDailiesAndTwoWeekliesWithUniqueIds() {
		List<Contract> all = ContractBoard.offered("swg:42", 20000);
		assertEquals(9, all.stream().filter(c -> !c.weekly()).count());
		assertEquals(2, all.stream().filter(Contract::weekly).count());
		assertEquals(all.size(), all.stream().map(Contract::id).distinct().count());
	}

	@Test
	void aDailyStaysForThreeDaysThenGoes() {
		String id = ContractBoard.offered("swg:42", 20000).get(0).id();
		assertEquals(1, ContractBoard.offered("swg:42", 20002).stream().filter(c -> c.id().equals(id)).count());
		assertEquals(0, ContractBoard.offered("swg:42", 20003).stream().filter(c -> c.id().equals(id)).count());
	}

	@Test
	void differentTownsHaveDifferentIds() {
		assertNotEquals(ContractBoard.offered("swg:42", 20000).get(0).id(), ContractBoard.offered("swg:43", 20000).get(0).id());
	}

	@Test
	void fareGrowsWithDistanceUpToTheCap() {
		assertEquals(20, Cities.fare(0, 20, 10, 500));
		assertEquals(70, Cities.fare(5000, 20, 10, 500));
		assertEquals(500, Cities.fare(1_000_000, 20, 10, 500));
	}

	@Test
	void directions() {
		assertEquals("north", Cities.direction(0, -10));
		assertEquals("east", Cities.direction(10, 0));
		assertEquals("south-west", Cities.direction(-10, 10));
	}
}
